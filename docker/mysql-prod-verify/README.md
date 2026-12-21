# ThingsBoard 3.6.4 MySQL Production-Readiness Verification Suite (Docker + WSL2)

This suite validates all 4 production-critical MySQL risks on **Linux (`lower_case_table_names=0`)** using **Docker Named Volumes** (native ext4 I/O inside WSL2, avoiding slow Windows bind mounts):

1. **Risk 1 — Linux Case Sensitivity & Least-Privilege Account**:
   - Enforces `lower_case_table_names=0`, `log_bin=ON`, `log_bin_trust_function_creators=0`, `transaction_isolation=READ-COMMITTED`, and `sql_require_primary_key=ON` (MySQL 8.0 / 8.4).
   - Runs schema init, 3.6.0→3.6.4 upgrade, and full telemetry/rule-chain/alarm E2E using the least-privilege `tb_app` account (NO `SUPER`, NO `CREATE ROUTINE`; includes schema-level `TRIGGER` so MySQL 8.0 exposes FK constraint names in `ERROR 1451` rather than redacting to `ERROR 1217`).
2. **Risk 2 — High-Concurrency Alarm Deadlock & Atomicity Stress**:
   - Hammers the same `(originator, type)` across 32 concurrent threads performing mixed `createOrUpdate`, `ack`, `clear`, `assign`, `unassign` operations via `MySqlAlarmDao` / `MySqlAlarmAtomicOperations`.
3. **Risk 3 — Million-Row `ts_kv` Bulk Ingestion, `EXPLAIN` Index Audit & Batched TTL Cleanup**:
   - Writes 1,000,000 `ts_kv` rows with `rewriteBatchedStatements=true`, audits `EXPLAIN` plans (no `ALL` full table scans), and executes live batched TTL deletion (`DELETE ... LIMIT 10000`) while running concurrent queries.
4. **Risk 4 — Backup / Restore (`mysqldump --single-transaction`) & Container Restart Recovery**.

## Usage (PowerShell on Windows + Docker Desktop WSL2)

```powershell
# Default: MySQL 8.4.8 (1,000,000 ts_kv rows)
.\docker\mysql-prod-verify\verify-all.ps1

# Test MySQL 8.0.46 or 5.7.44
.\docker\mysql-prod-verify\verify-all.ps1 -MySqlVersion 8.0.46
.\docker\mysql-prod-verify\verify-all.ps1 -MySqlVersion 5.7.44

# Quick smoke run (e.g. 200,000 ts_kv rows)
.\docker\mysql-prod-verify\verify-all.ps1 -MySqlVersion 8.4.8 -TsRows 200000
```
