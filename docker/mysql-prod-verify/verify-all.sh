#!/usr/bin/env bash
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

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
COMPOSE_FILE="${SCRIPT_DIR}/docker-compose.yml"

export MYSQL_VERSION="${MYSQL_VERSION:-8.4.8}"
export MYSQL_VERIFY_PORT="${MYSQL_VERIFY_PORT:-13306}"
export MYSQL_ROOT_PASSWORD="${MYSQL_ROOT_PASSWORD:-root_admin_pass}"
export MYSQL_DATABASE="${MYSQL_DATABASE:-thingsboard}"
export MYSQL_STRESS_TS_ROWS="${MYSQL_STRESS_TS_ROWS:-1000000}"
export MYSQL_STRESS_ALARM_THREADS="${MYSQL_STRESS_ALARM_THREADS:-32}"
export MYSQL_STRESS_ALARM_OPS="${MYSQL_STRESS_ALARM_OPS:-20}"

cleanup() {
  if [[ "${KEEP_CONTAINER:-false}" != "true" ]]; then
    docker compose -f "${COMPOSE_FILE}" down -v >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT

cd "${REPO_ROOT}"

echo "=== Starting Linux MySQL ${MYSQL_VERSION} (lower_case_table_names=0, Named Volume) ==="
docker compose -f "${COMPOSE_FILE}" down -v >/dev/null 2>&1 || true
docker compose -f "${COMPOSE_FILE}" up -d --wait

if [[ "${MYSQL_VERSION}" != 5.* ]]; then
  docker exec tb-mysql-prod-verify mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" -e "SET GLOBAL sql_require_primary_key = ON;"
fi

docker exec tb-mysql-prod-verify mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" -e "
  SELECT VERSION() AS version,
         @@lower_case_table_names AS lower_case_table_names,
         @@log_bin AS log_bin,
         @@log_bin_trust_function_creators AS trust_fn_creators;
  SHOW VARIABLES LIKE '%isolation%';
  SHOW GRANTS FOR 'tb_app'@'%';
"

JDBC_URL="jdbc:mysql://127.0.0.1:${MYSQL_VERIFY_PORT}/thingsboard?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true"
export MYSQL_TEST_URL="${JDBC_URL}"
export MYSQL_TEST_USERNAME="tb_app"
export MYSQL_TEST_PASSWORD="tb_app_pass"
export SPRING_DATASOURCE_URL="${JDBC_URL}"
export SPRING_DATASOURCE_USERNAME="tb_app"
export SPRING_DATASOURCE_PASSWORD="tb_app_pass"
export SPRING_DRIVER_CLASS_NAME="com.mysql.cj.jdbc.Driver"

echo "=== [Risk 1A] Schema, views, 0 functions & sql_require_primary_key=ON (tb_app) ==="
mvn test -pl dao -Dtest=MySqlScriptsCompatibilityTest -DfailIfNoTests=false

echo "=== [Risk 1B] Upgrade pipeline 3.6.0 -> 3.6.4 (tb_app) ==="
mvn test -pl application -Dtest=SqlDatabaseUpgradeServiceMySqlTest -DfailIfNoTests=false

echo "=== [Risk 1C] Full telemetry -> rule chain -> alarm E2E (lower_case_table_names=0) ==="
mvn test -pl application -Dtest=DualDatabaseTelemetryRuleAlarmIntegrationTest -DfailIfNoTests=false

echo "=== [Risk 2 & 3] Alarm Concurrency Stress + ${MYSQL_STRESS_TS_ROWS}-row ts_kv Write/EXPLAIN/TTL ==="
export MYSQL_STRESS_ENABLED="true"
mvn test -pl dao -Dtest=MySqlProductionStressVerificationTest -DfailIfNoTests=false

echo "=== [Risk 4] Backup, Restore & Container Restart Recovery ==="
docker exec tb-mysql-prod-verify sh -c "mysqldump -uroot -p${MYSQL_ROOT_PASSWORD} --single-transaction --set-gtid-purged=OFF thingsboard > /tmp/tb_backup.sql"
docker exec tb-mysql-prod-verify sh -c "mysql -uroot -p${MYSQL_ROOT_PASSWORD} -e 'DROP DATABASE IF EXISTS tb_restore_check; CREATE DATABASE tb_restore_check CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;' && mysql -uroot -p${MYSQL_ROOT_PASSWORD} tb_restore_check < /tmp/tb_backup.sql"
docker compose -f "${COMPOSE_FILE}" restart mysql-prod
sleep 5
docker exec tb-mysql-prod-verify mysqladmin ping -h 127.0.0.1 -utb_app -p"${MYSQL_TEST_PASSWORD}" --silent

echo "=== ALL 4 PRODUCTION RISKS PASSED ON LINUX MYSQL ${MYSQL_VERSION}! ==="
