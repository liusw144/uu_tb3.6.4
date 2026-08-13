/**
 * Copyright © 2016-2024 The Thingsboard Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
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
            statement.execute("ALTER TABLE ts_kv_dictionary MODIFY COLUMN key_id INT NOT NULL");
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
            assertThat(queryLong(connection, "SELECT is_default FROM tenant_profile WHERE is_default = 1 LIMIT 1")).isOne();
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
