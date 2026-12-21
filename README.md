# IoT Platform (Dual-Database Edition)

An IoT platform for device management, telemetry collection, rule engine processing, alarming, and visualization, with **hot-pluggable dual-database support** for **PostgreSQL** (including TimescaleDB and Cassandra hybrid modes) and **MySQL 5.7.44 / 8.0.46 / 8.4.8**.

## Dual-Database Support (PostgreSQL & MySQL 5.7 / 8.0 / 8.4)

### 1. Default Mode (PostgreSQL)

By default, the platform connects to PostgreSQL and loads zero MySQL plugin beans:

```properties
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/iot_platform
SPRING_DATASOURCE_USERNAME=postgres
SPRING_DATASOURCE_PASSWORD=postgres
```

### 2. Hot-Plug Switch to MySQL (5.7.44 / 8.0.46 / 8.4.8)

To switch to MySQL, simply point `SPRING_DATASOURCE_URL` to your MySQL database (`utf8mb4`). The JDBC driver (`com.mysql.cj.jdbc.Driver`), Hibernate dialect, MySQL schema/upgrade services, and isolated MySQL DAO plugins are **auto-detected and activated automatically**:

```properties
# Example for MySQL 5.7.44 / 8.0.46 / 8.4.8
SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/iot_platform?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true
SPRING_DATASOURCE_USERNAME=app_user
SPRING_DATASOURCE_PASSWORD=app_password
```

> **MySQL Notes:**
> - **Zero Stored Functions**: All alarm atomic operations run transactionally in Java (with MySQL `GET_LOCK()` + `SELECT ... FOR UPDATE`), so MySQL works out of the box with default `log_bin=ON` and `log_bin_trust_function_creators=0` (no `SUPER` privilege required).
> - **Cloud RDS / Group Replication Ready**: Every MySQL base table declares an explicit `PRIMARY KEY`, compatible with `sql_require_primary_key=ON` on MySQL 8.0 / 8.4. All views use `SQL SECURITY INVOKER` for clean `mysqldump` backup & cross-schema restore.
> - **Recommended Database Charset**: Create the schema with `CREATE DATABASE iot_platform CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`.
> - **Least-Privilege Account (MySQL 8.0 Note)**: No global/admin privileges (`SUPER`, `CREATE ROUTINE`) are required; on MySQL 8.0, grant schema-level `TRIGGER` (in addition to DML/DDL/`REFERENCES`) on the target database so MySQL returns detailed FK constraint names (`ERROR 1451` instead of redacted `ERROR 1217`) for friendly validation errors.
> - **Explicit Override (Optional)**: You may also explicitly set `DATABASE_SQL_TYPE=mysql` (or `postgres`) if desired.

### 3. Docker Compose (PostgreSQL / Hybrid / MySQL)

In `docker/.env`, set `DATABASE` to `postgres` (default), `hybrid`, or `mysql`:

```bash
# docker/.env
DATABASE=mysql
# Optional: specify MySQL image tag (5.7.44, 8.0.46, or 8.4.8; default is 8.4.8)
MYSQL_VERSION=8.4.8
```

Then run the install and startup scripts in `docker/` (`docker-install-tb.sh` / `docker-start-services.sh`).

### 4. Build & End-to-End Verification (JDK 11)

Build with JDK 11:

```bash
mvn test-compile -pl dao,application -am -P!yarn-build -Dskip.installnodenpm=true -Dskip.yarn=true -DskipTests
```

Run the full-flow telemetry + rule chain + alarm E2E test against any live PostgreSQL or MySQL instance (5.7 / 8.0 / 8.4):

```bash
# Example (MySQL 8.4.8)
export SPRING_DATASOURCE_URL="jdbc:mysql://127.0.0.1:3306/iot_platform?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true"
export SPRING_DATASOURCE_USERNAME=root
export SPRING_DATASOURCE_PASSWORD=root
export SPRING_DRIVER_CLASS_NAME=com.mysql.cj.jdbc.Driver
mvn test -pl application -Dtest=DualDatabaseTelemetryRuleAlarmIntegrationTest
```

For Linux Docker production-readiness verification (`lower_case_table_names=0`, least-privilege user, 32-thread alarm concurrency storm, million-row `ts_kv` ingestion + TTL cleanup, and `mysqldump` backup/restore), see [docker/mysql-prod-verify/README.md](./docker/mysql-prod-verify/README.md).

## License

This project is released under [MIT + NO CLAUDE License (MITNC-1.0)](./LICENSE).
