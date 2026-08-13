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

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class MySqlScriptsCompatibilityTest {

    @Test
    public void shouldInitializeModularMySqlScripts() throws Exception {
        String url = System.getenv("MYSQL_SCRIPTS_TEST_URL");
        Assume.assumeTrue("MYSQL_SCRIPTS_TEST_URL is required for this integration test", url != null && !url.isBlank());

        try (Connection connection = DriverManager.getConnection(url, "root", "root")) {
            MySqlInitializer.initDb(connection);
            assertThat(queryLong(connection, "SELECT COUNT(*) FROM information_schema.TABLES " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE'" )).isEqualTo(60L);
            assertThat(queryLong(connection, "SELECT COUNT(*) FROM information_schema.VIEWS " +
                    "WHERE TABLE_SCHEMA = DATABASE()" )).isEqualTo(5L);
            assertThat(queryLong(connection, "SELECT COUNT(*) FROM information_schema.ROUTINES " +
                    "WHERE ROUTINE_SCHEMA = DATABASE() AND ROUTINE_TYPE = 'FUNCTION'" )).isEqualTo(6L);
            assertThat(queryLong(connection, "SELECT schema_version FROM tb_schema_settings")).isEqualTo(3006004L);
            Map<String, String> expectedTextColumns = new LinkedHashMap<>();
            expectedTextColumns.put("dashboard.configuration", "longtext");
            expectedTextColumns.put("attribute_kv.str_v", "longtext");
            expectedTextColumns.put("ts_kv.str_v", "longtext");
            expectedTextColumns.put("ts_kv_latest.str_v", "longtext");
            expectedTextColumns.put("notification_template.configuration", "longtext");
            expectedTextColumns.put("rpc.request", "longtext");
            expectedTextColumns.put("rule_node_state.state_data", "mediumtext");
            expectedTextColumns.put("widget_type.image", "mediumtext");
            for (Map.Entry<String, String> expected : expectedTextColumns.entrySet()) {
                String[] column = expected.getKey().split("\\.");
                assertThat(queryString(connection, "SELECT DATA_TYPE FROM information_schema.COLUMNS " +
                        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = '" + column[0] +
                        "' AND COLUMN_NAME = '" + column[1] + "'"))
                        .as(expected.getKey()).isEqualTo(expected.getValue());
            }

            assertThat(queryLong(connection, "SELECT EXISTS(SELECT 1 FROM information_schema.STATISTICS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'resource' " +
                    "AND INDEX_NAME = 'idx_resource_etag' AND SUB_PART = 150)")).isOne();

            verifyLongTextRoundTrip(connection, "attribute_kv", "str_v",
                    "INSERT INTO attribute_kv(entity_type, entity_id, attribute_type, attribute_key, str_v) " +
                            "VALUES ('DEVICE', '00000000-0000-0000-0000-000000000001', 'SERVER_SCOPE', 'large', ?)",
                    "SELECT str_v FROM attribute_kv WHERE attribute_key = 'large'");
            verifyLongTextRoundTrip(connection, "device_credentials", "credentials_value",
                    "INSERT INTO device_credentials(id, created_time, credentials_value) " +
                            "VALUES ('00000000-0000-0000-0000-000000000002', 0, ?)",
                    "SELECT credentials_value FROM device_credentials " +
                            "WHERE id = '00000000-0000-0000-0000-000000000002'");
            verifyMySqlNumericSortExpression(connection);
            verifyAlarmFunctionsWithLargeNullablePayload(connection);
        }
    }

    private void verifyMySqlNumericSortExpression(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO attribute_kv(entity_type, entity_id, attribute_type, attribute_key, long_v) " +
                    "VALUES ('DEVICE', '00000000-0000-0000-0000-000000000001', 'SERVER_SCOPE', " +
                    "'numeric-sort', 42)");
        }
        assertThat(queryLong(connection, "SELECT COALESCE(dbl_v, CAST(long_v AS DECIMAL(65, 30)), " +
                "CASE WHEN bool_v THEN 1 ELSE 0 END) FROM attribute_kv WHERE attribute_key = 'numeric-sort'"))
                .isEqualTo(42L);
    }

    private void verifyAlarmFunctionsWithLargeNullablePayload(Connection connection) throws Exception {
        String tenantProfileId = "00000000-0000-0000-0000-000000000009";
        String tenantId = "00000000-0000-0000-0000-000000000010";
        String alarmId = "00000000-0000-0000-0000-000000000011";
        String originatorId = "00000000-0000-0000-0000-000000000012";
        String details = "告".repeat(30000);
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO tenant_profile(id, created_time, name, is_default) VALUES ('" +
                    tenantProfileId + "', 0, 'mysql-test', 0)");
            statement.executeUpdate("INSERT INTO tenant(id, created_time, tenant_profile_id, title) VALUES ('" +
                    tenantId + "', 0, '" + tenantProfileId + "', 'mysql-test')");
        }
        String sql = "SELECT create_or_update_active_alarm(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, tenantId);
            statement.setString(2, "13814000-1dd2-11b2-8080-808080808080");
            statement.setString(3, alarmId);
            statement.setLong(4, 1L);
            statement.setString(5, originatorId);
            statement.setInt(6, 5);
            statement.setString(7, "large-payload");
            statement.setString(8, "CRITICAL");
            statement.setLong(9, 1L);
            statement.setLong(10, 2L);
            statement.setString(11, details);
            statement.setBoolean(12, false);
            statement.setBoolean(13, false);
            statement.setBoolean(14, false);
            statement.setString(15, null);
            statement.setBoolean(16, true);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                assertThat(resultSet.getString(1)).contains("\"created\":true").contains(details);
            }
        }
        assertThat(queryString(connection, "SELECT additional_info FROM alarm WHERE id = '" + alarmId + "'"))
                .isEqualTo(details);

        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT update_alarm(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            statement.setString(1, tenantId);
            statement.setString(2, alarmId);
            statement.setString(3, "CRITICAL");
            statement.setLong(4, 1L);
            statement.setLong(5, 2L);
            statement.setString(6, null);
            statement.setBoolean(7, false);
            statement.setBoolean(8, false);
            statement.setBoolean(9, false);
            statement.setString(10, null);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                assertThat(resultSet.getString(1)).contains("\"modified\":true");
            }
        }
        assertThat(queryString(connection, "SELECT additional_info FROM alarm WHERE id = '" + alarmId + "'"))
                .isNull();
    }

    private void verifyLongTextRoundTrip(Connection connection, String table, String column,
                                         String insertSql, String selectSql) throws Exception {
        String value = "四".repeat(30000);
        try (PreparedStatement insert = connection.prepareStatement(insertSql)) {
            insert.setString(1, value);
            insert.executeUpdate();
        }
        assertThat(queryString(connection, selectSql)).as(table + "." + column).isEqualTo(value);
    }

    private long queryLong(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery(sql)) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getLong(1);
        }
    }

    private String queryString(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery(sql)) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getString(1);
        }
    }
}
