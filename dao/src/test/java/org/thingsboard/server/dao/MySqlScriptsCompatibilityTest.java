/**
 * Copyright © 2016-2024 The Thingsboard Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 */
package org.thingsboard.server.dao;

import org.junit.Assume;
import org.junit.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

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
