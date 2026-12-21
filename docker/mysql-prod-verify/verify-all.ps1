#
# Copyright © 2016-2024 The Thingsboard Authors
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

param(
    [string]$MySqlVersion = "8.4.8",
    [int]$Port = 13306,
    [int]$TsRows = 1000000,
    [int]$AlarmThreads = 32,
    [int]$AlarmOps = 20,
    [string]$JavaHome = "D:\software\java\jdk11",
    [switch]$KeepContainer
)

$ErrorActionPreference = "Stop"

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$composeFile = Join-Path $PSScriptRoot "docker-compose.yml"

$env:JAVA_HOME = $JavaHome
$env:Path = "$JavaHome\bin;$env:Path"
$env:MYSQL_VERSION = $MySqlVersion
$env:MYSQL_VERIFY_PORT = "$Port"
$env:MYSQL_ROOT_PASSWORD = "root_admin_pass"
$env:MYSQL_DATABASE = "thingsboard"

Write-Host "============================================================" -ForegroundColor Cyan
Write-Host " ThingsBoard 3.6.4 MySQL Production Verification Suite" -ForegroundColor Cyan
Write-Host " Image: mysql:$MySqlVersion | Port: 127.0.0.1:$Port | TsRows: $TsRows" -ForegroundColor Cyan
Write-Host "============================================================" -ForegroundColor Cyan

# Check Docker daemon
docker info *> $null
if ($LASTEXITCODE -ne 0) {
    throw "Docker daemon is not reachable. Please start Docker Desktop (WSL2 engine) and retry."
}

Push-Location $repoRoot
try {
    Write-Host "`n[Step 0] Starting Linux MySQL $MySqlVersion container (lower_case_table_names=0, Named Volume)..." -ForegroundColor Yellow
    docker compose -f $composeFile down -v *> $null
    docker compose -f $composeFile up -d --wait
    if ($LASTEXITCODE -ne 0) { throw "Failed to start mysql-prod container" }

    Write-Host "`n[Step 1] Auditing Linux MySQL server parameters & least-privilege grants..." -ForegroundColor Yellow
    if (-not $MySqlVersion.StartsWith("5.")) {
        docker exec tb-mysql-prod-verify mysql -uroot -proot_admin_pass -e "SET GLOBAL sql_require_primary_key = ON;"
    }
    docker exec tb-mysql-prod-verify mysql -uroot -proot_admin_pass -e "
        SELECT VERSION() AS version,
               @@lower_case_table_names AS lower_case_table_names,
               @@log_bin AS log_bin,
               @@log_bin_trust_function_creators AS trust_fn_creators,
               @@transaction_isolation AS tx_isolation;
        SHOW GRANTS FOR 'tb_app'@'%';
    "

    $jdbcUrl = "jdbc:mysql://127.0.0.1:$Port/thingsboard?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true"
    $env:MYSQL_TEST_URL = $jdbcUrl
    $env:MYSQL_TEST_USERNAME = "tb_app"
    $env:MYSQL_TEST_PASSWORD = "tb_app_pass"
    $env:SPRING_DATASOURCE_URL = $jdbcUrl
    $env:SPRING_DATASOURCE_USERNAME = "tb_app"
    $env:SPRING_DATASOURCE_PASSWORD = "tb_app_pass"
    $env:SPRING_DRIVER_CLASS_NAME = "com.mysql.cj.jdbc.Driver"

    Write-Host "`n[Risk 1A] Schema, views, 0 stored functions & sql_require_primary_key=ON via least-privilege tb_app..." -ForegroundColor Yellow
    mvn test -pl dao "-Dtest=MySqlScriptsCompatibilityTest" "-DfailIfNoTests=false"
    if ($LASTEXITCODE -ne 0) { throw "Risk 1A (MySqlScriptsCompatibilityTest) failed" }

    Write-Host "`n[Risk 1B] Upgrade pipeline (3.6.0 -> 3.6.4) via least-privilege tb_app..." -ForegroundColor Yellow
    mvn test -pl application "-Dtest=SqlDatabaseUpgradeServiceMySqlTest" "-DfailIfNoTests=false"
    if ($LASTEXITCODE -ne 0) { throw "Risk 1B (SqlDatabaseUpgradeServiceMySqlTest) failed" }

    Write-Host "`n[Risk 1C] Full telemetry -> rule chain -> alarm -> query E2E on Linux lower_case_table_names=0..." -ForegroundColor Yellow
    mvn test -pl application "-Dtest=DualDatabaseTelemetryRuleAlarmIntegrationTest" "-DfailIfNoTests=false"
    if ($LASTEXITCODE -ne 0) { throw "Risk 1C (DualDatabaseTelemetryRuleAlarmIntegrationTest) failed" }

    Write-Host "`n[Risk 2 & 3] High-concurrency Alarm Deadlock Stress + $TsRows-row ts_kv Write, EXPLAIN & TTL Cleanup..." -ForegroundColor Yellow
    $env:MYSQL_STRESS_ENABLED = "true"
    $env:MYSQL_STRESS_TS_ROWS = "$TsRows"
    $env:MYSQL_STRESS_ALARM_THREADS = "$AlarmThreads"
    $env:MYSQL_STRESS_ALARM_OPS = "$AlarmOps"
    mvn test -pl dao "-Dtest=MySqlProductionStressVerificationTest" "-DfailIfNoTests=false"
    if ($LASTEXITCODE -ne 0) { throw "Risk 2/3 (MySqlProductionStressVerificationTest) failed" }

    Write-Host "`n[Risk 4] Backup (mysqldump --single-transaction), Restore Verification & Container Restart Recovery..." -ForegroundColor Yellow
    docker exec tb-mysql-prod-verify sh -c "mysqldump -uroot -proot_admin_pass --single-transaction --set-gtid-purged=OFF thingsboard > /tmp/tb_backup.sql && ls -lh /tmp/tb_backup.sql"
    if ($LASTEXITCODE -ne 0) { throw "mysqldump failed" }

    docker exec tb-mysql-prod-verify sh -c "mysql -uroot -proot_admin_pass -e 'DROP DATABASE IF EXISTS tb_restore_check; CREATE DATABASE tb_restore_check CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;' && mysql -uroot -proot_admin_pass tb_restore_check < /tmp/tb_backup.sql"
    if ($LASTEXITCODE -ne 0) { throw "Restore into tb_restore_check failed" }

    $counts = docker exec tb-mysql-prod-verify mysql -uroot -proot_admin_pass -N -e "
        SELECT (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='thingsboard'),
               (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='tb_restore_check');
    "
    Write-Host "Backup/Restore object counts (source vs restored): $counts"
    $parts = ($counts.Trim() -split '\s+')
    if ($parts[0] -ne $parts[1]) {
        throw "Restored table/view count mismatch: source=$($parts[0]) restored=$($parts[1])"
    }

    docker compose -f $composeFile restart mysql-prod
    Start-Sleep -Seconds 5
    docker exec tb-mysql-prod-verify mysqladmin ping -h 127.0.0.1 -utb_app -ptb_app_pass --silent
    if ($LASTEXITCODE -ne 0) { throw "Container restart recovery check failed" }

    Write-Host "`n============================================================" -ForegroundColor Green
    Write-Host " ALL 4 PRODUCTION RISKS PASSED ON LINUX MYSQL $MySqlVersion!" -ForegroundColor Green
    Write-Host "============================================================" -ForegroundColor Green
} finally {
    if (-not $KeepContainer) {
        Write-Host "`nCleaning up Docker verification container and volume..." -ForegroundColor DarkGray
        $prevPref = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        docker compose -f $composeFile down -v 2>$null | Out-Null
        $ErrorActionPreference = $prevPref
    }
    Pop-Location
}
