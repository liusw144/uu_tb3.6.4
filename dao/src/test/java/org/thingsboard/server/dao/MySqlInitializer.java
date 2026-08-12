/**
 * Copyright © 2016-2024 The Thingsboard Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 */
package org.thingsboard.server.dao;

import com.google.common.base.Charsets;
import com.google.common.io.Resources;
import lombok.extern.slf4j.Slf4j;

import java.net.URL;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

@Slf4j
public class MySqlInitializer {

    private static final List<String> SQL_FILES = List.of(
            "mysql/schema-entities.sql",
            "mysql/schema-entities-idx.sql",
            "mysql/schema-views-and-functions.sql",
            "mysql/schema-ts.sql",
            "sql/system-data.sql");

    public static void initDb(Connection connection) {
        cleanUpDb(connection);
        log.info("Initializing MySQL 5.7 test database...");
        try {
            for (String sqlFile : SQL_FILES) {
                URL url = Resources.getResource(sqlFile);
                String sql = Resources.toString(url, Charsets.UTF_8);
                for (String statementText : sql.split("(?m)^\\s*-- STATEMENT --\\s*$")) {
                    String statement = statementText.trim();
                    if (!statement.isEmpty()) {
                        connection.createStatement().execute(statement);
                    }
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Unable to initialize MySQL test database", e);
        }
        log.info("MySQL 5.7 test database initialized");
    }

    private static void cleanUpDb(Connection connection) {
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET FOREIGN_KEY_CHECKS = 0");
            List<String> views = new ArrayList<>();
            try (ResultSet result = statement.executeQuery(
                    "SELECT TABLE_NAME FROM information_schema.VIEWS WHERE TABLE_SCHEMA = DATABASE()")) {
                while (result.next()) {
                    views.add(result.getString(1));
                }
            }
            for (String view : views) {
                statement.execute("DROP VIEW IF EXISTS `" + view.replace("`", "``") + "`");
            }
            List<String> tables = new ArrayList<>();
            try (ResultSet result = statement.executeQuery(
                    "SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE'")) {
                while (result.next()) {
                    tables.add(result.getString(1));
                }
            }
            for (String table : tables) {
                statement.execute("DROP TABLE IF EXISTS `" + table.replace("`", "``") + "`");
            }
            statement.execute("SET FOREIGN_KEY_CHECKS = 1");
        } catch (Exception e) {
            throw new RuntimeException("Unable to clean MySQL test database", e);
        }
    }
}
