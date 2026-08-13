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
package org.thingsboard.server.service.install;

import org.junit.Assume;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class SqlDatabaseUpgradeServiceMySqlTest {

    @Test
    public void shouldRepairLegacyMySqlSchemaWhenUpgradingFrom363() throws Exception {
        String url = System.getenv("MYSQL_UPGRADE_TEST_URL");
        Assume.assumeTrue("MYSQL_UPGRADE_TEST_URL is required for this integration test", url != null && !url.isBlank());

        try (Connection connection = DriverManager.getConnection(url, "root", "root");
             Statement statement = connection.createStatement()) {
            statement.execute("UPDATE tb_schema_settings SET schema_version = 3006003");
            statement.execute("ALTER TABLE tenant_profile MODIFY COLUMN is_default VARCHAR(5) NULL");
            statement.execute("UPDATE tenant_profile SET is_default = 't' WHERE is_default = '1'");
            statement.execute("DELETE FROM attribute_kv WHERE attribute_key = 'large'");
            statement.execute("DELETE FROM device_credentials WHERE id = '00000000-0000-0000-0000-000000000002'");
            statement.execute("ALTER TABLE attribute_kv MODIFY COLUMN str_v TEXT NULL");
            statement.execute("ALTER TABLE rule_node_state MODIFY COLUMN state_data TEXT NOT NULL");
            statement.execute("ALTER TABLE device_credentials MODIFY COLUMN credentials_value VARCHAR(255) NULL");
            statement.execute("ALTER TABLE ts_kv_dictionary MODIFY COLUMN key_id INT NOT NULL");
            statement.execute("DROP FUNCTION update_alarm");
            statement.execute("CREATE FUNCTION update_alarm(t_id VARCHAR(36), a_id VARCHAR(36), " +
                    "a_severity VARCHAR(255), a_start_ts BIGINT, a_end_ts BIGINT, a_details VARCHAR(2000), " +
                    "a_propagate VARCHAR(5), a_propagate_to_owner VARCHAR(5), a_propagate_to_tenant VARCHAR(5), " +
                    "a_propagation_types VARCHAR(255)) RETURNS TEXT DETERMINISTIC RETURN '{\"success\":false}'");
            statement.execute("ALTER TABLE device DROP COLUMN prod_id");
            statement.execute("DROP TABLE yys_product_manufactor");
            statement.execute("DROP TABLE yys_product_kind");
            statement.execute("DROP TABLE yys_product");
        }

        SqlDatabaseUpgradeService service = new SqlDatabaseUpgradeService();
        ReflectionTestUtils.setField(service, "dbUrl", url);
        ReflectionTestUtils.setField(service, "dbUserName", "root");
        ReflectionTestUtils.setField(service, "dbPassword", "root");
        InstallScripts installScripts = mock(InstallScripts.class);
        when(installScripts.getDataDir()).thenReturn(Paths.get("src", "main", "data").toAbsolutePath().toString());
        ReflectionTestUtils.setField(service, "installScripts", installScripts);

        service.upgradeDatabase("3.6.3");

        try (Connection connection = DriverManager.getConnection(url, "root", "root")) {
            assertThat(queryLong(connection, "SELECT schema_version FROM tb_schema_settings")).isEqualTo(3006004L);
            assertThat(queryString(connection, "SELECT DATA_TYPE FROM information_schema.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tenant_profile' AND COLUMN_NAME = 'is_default'"))
                    .isEqualTo("tinyint");
            assertThat(queryLong(connection, "SELECT COUNT(*) FROM tenant_profile WHERE is_default NOT IN (0, 1)")).isZero();
            assertThat(queryString(connection, "SELECT EXTRA FROM information_schema.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ts_kv_dictionary' AND COLUMN_NAME = 'key_id'"))
                    .isEqualTo("auto_increment");
            assertThat(queryLong(connection, "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() " +
                    "AND TABLE_NAME IN ('yys_product', 'yys_product_kind', 'yys_product_manufactor')")).isEqualTo(3L);
            assertThat(queryLong(connection, "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() " +
                    "AND TABLE_NAME = 'device' AND COLUMN_NAME = 'prod_id'" )).isOne();
            assertThat(queryString(connection, "SELECT DATA_TYPE FROM information_schema.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'dashboard' AND COLUMN_NAME = 'configuration'"))
                    .isEqualTo("longtext");
            assertThat(queryString(connection, "SELECT DATA_TYPE FROM information_schema.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'attribute_kv' AND COLUMN_NAME = 'str_v'"))
                    .isEqualTo("longtext");
            assertThat(queryString(connection, "SELECT DATA_TYPE FROM information_schema.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'rule_node_state' AND COLUMN_NAME = 'state_data'"))
                    .isEqualTo("mediumtext");
            assertThat(queryString(connection, "SELECT DATA_TYPE FROM information_schema.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'device_credentials' AND COLUMN_NAME = 'credentials_value'"))
                    .isEqualTo("longtext");
            assertThat(queryString(connection, "SELECT DATA_TYPE FROM information_schema.ROUTINES " +
                    "WHERE ROUTINE_SCHEMA = DATABASE() AND ROUTINE_NAME = 'update_alarm'"))
                    .isEqualTo("longtext");
            assertThat(queryString(connection, "SELECT DATA_TYPE FROM information_schema.PARAMETERS " +
                    "WHERE SPECIFIC_SCHEMA = DATABASE() AND SPECIFIC_NAME = 'update_alarm' AND PARAMETER_NAME = 'a_propagate'"))
                    .isEqualTo("tinyint");
        }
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
