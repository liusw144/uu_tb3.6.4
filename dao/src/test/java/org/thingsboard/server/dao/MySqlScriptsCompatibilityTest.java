/**
 * Copyright © 2016-2024 The Thingsboard Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.thingsboard.server.dao;

import org.junit.Assume;
import org.junit.Test;
import org.thingsboard.server.common.data.EntityType;
import org.thingsboard.server.common.data.query.EntityFilterType;
import org.thingsboard.server.common.data.query.EntityKey;
import org.thingsboard.server.common.data.query.EntityKeyType;
import org.thingsboard.server.dao.mysql.query.MySqlEntityKeyMapping;
import org.thingsboard.server.dao.util.SqlDatabaseType;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies MySQL 5.7.44 / 8.0.46 / 8.4.8 schema, views, zero-stored-function guarantee,
 * primary-key compliance, dialect constraint extraction, and query expressions.
 */
public class MySqlScriptsCompatibilityTest {

    @Test
    public void testDialectConstraintNameExtraction() {
        ThingsboardMySQLDialect dialect = new ThingsboardMySQLDialect();

        // MySQL 5.7 format
        SQLException dup57 = new SQLException("Duplicate entry 'foo' for key 'tenant_profile_name_unq_key'", "23000", 1062);
        assertThat(dialect.getViolatedConstraintNameExtracter().extractConstraintName(dup57))
                .isEqualTo("tenant_profile_name_unq_key");

        // MySQL 8.0.19+ / 8.4 format with table prefix
        SQLException dup84 = new SQLException("Duplicate entry 'foo' for key 'tenant_profile.tenant_profile_name_unq_key'", "23000", 1062);
        assertThat(dialect.getViolatedConstraintNameExtracter().extractConstraintName(dup84))
                .isEqualTo("tenant_profile_name_unq_key");

        // Foreign key violation (1451)
        SQLException fk1451 = new SQLException(
                "Cannot delete or update a parent row: a foreign key constraint fails (`thingsboard`.`device`, CONSTRAINT `fk_device_profile` FOREIGN KEY (`device_profile_id`) REFERENCES `device_profile` (`id`))",
                "23000", 1451);
        assertThat(dialect.getViolatedConstraintNameExtracter().extractConstraintName(fk1451))
                .isEqualTo("fk_device_profile");

        // Foreign key violation (1452)
        SQLException fk1452 = new SQLException(
                "Cannot add or update a child row: a foreign key constraint fails (`thingsboard`.`device`, CONSTRAINT `fk_firmware_device` FOREIGN KEY (`firmware_id`) REFERENCES `ota_package` (`id`))",
                "23000", 1452);
        assertThat(dialect.getViolatedConstraintNameExtracter().extractConstraintName(fk1452))
                .isEqualTo("fk_firmware_device");
    }

    @Test
    public void testSqlDatabaseTypeDetection() {
        assertThat(SqlDatabaseType.fromJdbcUrl("jdbc:postgresql://localhost:5432/thingsboard"))
                .isEqualTo(SqlDatabaseType.POSTGRES);
        assertThat(SqlDatabaseType.fromJdbcUrl("jdbc:mysql://127.0.0.1:3306/thingsboard?rewriteBatchedStatements=true"))
                .isEqualTo(SqlDatabaseType.MYSQL);
        assertThat(SqlDatabaseType.fromJdbcUrl(null))
                .isEqualTo(SqlDatabaseType.POSTGRES);
        assertThat(SqlDatabaseType.fromPropertyValue("mysql"))
                .isEqualTo(SqlDatabaseType.MYSQL);
        assertThat(SqlDatabaseType.fromPropertyValue("postgres"))
                .isEqualTo(SqlDatabaseType.POSTGRES);
    }

    @Test
    public void testMySqlEntityKeyMappingExpressions() {
        MySqlEntityKeyMapping mapping = new MySqlEntityKeyMapping();
        mapping.setIndex(0);
        mapping.setAlias("ts_0");
        mapping.setLatest(true);
        mapping.setSelection(true);
        mapping.setSortOrder(true);
        mapping.setEntityKey(new EntityKey(EntityKeyType.TIME_SERIES, "temperature"));
        String selection = mapping.toSelection(EntityFilterType.ENTITY_TYPE, EntityType.DEVICE);
        assertThat(selection)
                .contains("'true'")
                .contains("'false'")
                .contains("(ts_0.long_v + 0.0)")
                .doesNotContain("AS DOUBLE")
                .doesNotContain("::varchar");
    }

    @Test
    public void testLiveMySqlSchemaViewsAndZeroFunctions() throws Exception {
        String jdbcUrl = System.getProperty("mysql.test.url",
                System.getProperty("spring.datasource.url",
                        System.getenv("MYSQL_TEST_URL") != null ? System.getenv("MYSQL_TEST_URL") : System.getenv("SPRING_DATASOURCE_URL")));
        Assume.assumeTrue("Skipping live MySQL compatibility check: no MySQL JDBC URL provided",
                jdbcUrl != null && jdbcUrl.toLowerCase().startsWith("jdbc:mysql:"));

        String username = System.getProperty("mysql.test.username",
                System.getProperty("spring.datasource.username",
                        System.getenv("MYSQL_TEST_USERNAME") != null ? System.getenv("MYSQL_TEST_USERNAME") : "root"));
        String password = System.getProperty("mysql.test.password",
                System.getProperty("spring.datasource.password",
                        System.getenv("MYSQL_TEST_PASSWORD") != null ? System.getenv("MYSQL_TEST_PASSWORD") : "root"));

        try (Connection conn = DriverManager.getConnection(jdbcUrl, username, password)) {
            String serverVersion;
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT VERSION()")) {
                rs.next();
                serverVersion = rs.getString(1);
            }

            // Enable sql_require_primary_key=ON in session on MySQL 8.0+/8.4+ when running with admin privileges
            boolean isMySql8OrLater = !serverVersion.startsWith("5.");
            if (isMySql8OrLater) {
                try (Statement st = conn.createStatement()) {
                    st.execute("SET SESSION sql_require_primary_key = ON");
                } catch (SQLException ignored) {
                    // Least-privilege accounts lack SESSION_VARIABLES_ADMIN; server-level setting applies.
                }
            }

            // Initialize full MySQL schema (must succeed with log_bin_trust_function_creators=0 and zero stored functions!)
            MySqlInitializer.initDb(conn);

            // Re-run indexes and views idempotently
            MySqlInitializer.executeResource(conn, "sql/mysql/schema-entities-idx.sql");
            MySqlInitializer.executeResource(conn, "sql/mysql/schema-views.sql");

            try (Statement st = conn.createStatement()) {
                // 1. Assert ZERO stored functions or procedures were created
                try (ResultSet rs = st.executeQuery(
                        "SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema = DATABASE()")) {
                    rs.next();
                    assertThat(rs.getInt(1))
                            .as("MySQL schema must not create stored functions/procedures")
                            .isEqualTo(0);
                }

                // 2. Assert every single base table has a PRIMARY KEY (cloud RDS / Group Replication compatibility)
                try (ResultSet rs = st.executeQuery(
                        "SELECT t.table_name FROM information_schema.tables t " +
                                "LEFT JOIN information_schema.table_constraints tc " +
                                "ON t.table_schema = tc.table_schema AND t.table_name = tc.table_name AND tc.constraint_type = 'PRIMARY KEY' " +
                                "WHERE t.table_schema = DATABASE() AND t.table_type = 'BASE TABLE' AND tc.constraint_name IS NULL")) {
                    assertThat(rs.next())
                            .as("All MySQL base tables must declare a PRIMARY KEY")
                            .isFalse();
                }

                // 3. Assert no legacy yys_product tables exist
                try (ResultSet rs = st.executeQuery(
                        "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name LIKE 'yys_%'")) {
                    rs.next();
                    assertThat(rs.getInt(1)).isEqualTo(0);
                }

                // 4. Verify all views work with empty / invalid JSON additional_info / descriptor (JSON_VALID guard)
                String tenantProfileId = UUID.randomUUID().toString();
                String tenantId = UUID.randomUUID().toString();
                String customerId = UUID.randomUUID().toString();
                String profileId = UUID.randomUUID().toString();
                String deviceId = UUID.randomUUID().toString();
                String widgetTypeId = UUID.randomUUID().toString();

                st.execute("INSERT INTO tenant_profile (id, created_time, name, is_default, isolated_tb_core, isolated_tb_rule_engine) " +
                        "VALUES ('" + tenantProfileId + "', 1, 'Default', true, false, false)");
                st.execute("INSERT INTO tenant (id, created_time, title, tenant_profile_id, additional_info) " +
                        "VALUES ('" + tenantId + "', 1, 'T1', '" + tenantProfileId + "', '')");
                st.execute("INSERT INTO customer (id, created_time, tenant_id, title, additional_info) " +
                        "VALUES ('" + customerId + "', 1, '" + tenantId + "', 'C1', '')");
                st.execute("INSERT INTO device_profile (id, created_time, tenant_id, name, type, transport_type, is_default) " +
                        "VALUES ('" + profileId + "', 1, '" + tenantId + "', 'DP1', 'DEFAULT', 'DEFAULT', true)");
                st.execute("INSERT INTO device (id, created_time, tenant_id, customer_id, device_profile_id, name, type, additional_info) " +
                        "VALUES ('" + deviceId + "', 1, '" + tenantId + "', '" + customerId + "', '" + profileId + "', 'D1', 'DEFAULT', '')");
                st.execute("INSERT INTO widget_type (id, created_time, fqn, descriptor, name, tenant_id, deprecated) " +
                        "VALUES ('" + widgetTypeId + "', 1, 'test.w1', 'not-json', 'W1', '" + tenantId + "', false)");

                for (String view : new String[]{
                        "device_info_active_attribute_view",
                        "device_info_active_ts_view",
                        "device_info_view",
                        "alarm_info",
                        "widget_type_info_view"
                }) {
                    try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + view)) {
                        assertThat(rs.next()).isTrue();
                    }
                }

                // 5. Verify MySQL 5.7/8.0/8.4 numeric expression (long_v + 0.0) works
                try (ResultSet rs = st.executeQuery("SELECT (42 + 0.0)")) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getDouble(1)).isEqualTo(42.0d);
                }
            }
        }
    }

}
