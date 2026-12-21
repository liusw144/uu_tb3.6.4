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

import com.google.common.base.Charsets;
import com.google.common.io.Resources;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

@Slf4j
public class MySqlInitializer {

    private static final List<String> SQL_FILES = List.of(
            "sql/mysql/schema-entities.sql",
            "sql/mysql/schema-entities-idx.sql",
            "sql/mysql/schema-views.sql",
            "sql/mysql/schema-ts.sql",
            "sql/mysql/schema-ts-latest.sql",
            "sql/mysql/system-data.sql");

    public static void initDb(Connection conn) {
        cleanUpDb(conn);
        log.info("Initializing MySQL DB...");
        try {
            for (String sqlFile : SQL_FILES) {
                executeResource(conn, sqlFile);
            }
        } catch (IOException | SQLException e) {
            throw new RuntimeException("Unable to init the MySQL database. Reason: " + e.getMessage(), e);
        }
        log.info("MySQL DB is initialized!");
    }

    public static void executeResource(Connection conn, String resourcePath) throws IOException, SQLException {
        URL sqlFileUrl = Resources.getResource(resourcePath);
        String sql = Resources.toString(sqlFileUrl, Charsets.UTF_8);
        executeSqlScript(conn, sql);
    }

    public static void executeSqlScript(Connection conn, String script) throws SQLException {
        List<String> statements = splitStatements(script);
        try (Statement stmt = conn.createStatement()) {
            for (String statement : statements) {
                try {
                    stmt.execute(statement);
                } catch (SQLException e) {
                    int code = e.getErrorCode();
                    if (code == 1061 || code == 1826 || code == 1022) {
                        log.debug("Ignoring idempotent MySQL DDL error {} for statement: {}", code, statement);
                    } else {
                        throw new SQLException("Failed executing MySQL statement: " + statement + " -> " + e.getMessage(),
                                e.getSQLState(), e.getErrorCode(), e);
                    }
                }
            }
        }
    }

    public static void cleanUpDb(Connection conn) {
        log.info("Cleaning up MySQL DB...");
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SET FOREIGN_KEY_CHECKS = 0");
            List<String> views = new ArrayList<>();
            List<String> tables = new ArrayList<>();
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT table_name, table_type FROM information_schema.tables WHERE table_schema = DATABASE()")) {
                while (rs.next()) {
                    String name = rs.getString(1);
                    String type = rs.getString(2);
                    if ("VIEW".equalsIgnoreCase(type)) {
                        views.add(name);
                    } else {
                        tables.add(name);
                    }
                }
            }
            for (String view : views) {
                stmt.execute("DROP VIEW IF EXISTS `" + view + "`");
            }
            for (String table : tables) {
                stmt.execute("DROP TABLE IF EXISTS `" + table + "`");
            }
            stmt.execute("SET FOREIGN_KEY_CHECKS = 1");
        } catch (SQLException e) {
            throw new RuntimeException("Unable to clean up the MySQL database. Reason: " + e.getMessage(), e);
        }
    }

    public static List<String> splitStatements(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inBacktick = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        int len = script.length();
        for (int i = 0; i < len; i++) {
            char c = script.charAt(i);
            char next = (i + 1 < len) ? script.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    current.append(c);
                }
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i++;
                }
                continue;
            }

            if (!inSingleQuote && !inDoubleQuote && !inBacktick) {
                if (c == '-' && next == '-' && (i + 2 >= len || Character.isWhitespace(script.charAt(i + 2)))) {
                    inLineComment = true;
                    i++;
                    continue;
                }
                if (c == '/' && next == '*') {
                    inBlockComment = true;
                    i++;
                    continue;
                }
            }

            if (c == '\\' && (inSingleQuote || inDoubleQuote) && i + 1 < len) {
                current.append(c).append(next);
                i++;
                continue;
            }
            if (c == '\'' && !inDoubleQuote && !inBacktick) {
                inSingleQuote = !inSingleQuote;
                current.append(c);
                continue;
            }
            if (c == '"' && !inSingleQuote && !inBacktick) {
                inDoubleQuote = !inDoubleQuote;
                current.append(c);
                continue;
            }
            if (c == '`' && !inSingleQuote && !inDoubleQuote) {
                inBacktick = !inBacktick;
                current.append(c);
                continue;
            }

            if (c == ';' && !inSingleQuote && !inDoubleQuote && !inBacktick) {
                String trimmed = current.toString().trim();
                if (!trimmed.isEmpty()) {
                    statements.add(trimmed);
                }
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        String tail = current.toString().trim();
        if (!tail.isEmpty()) {
            statements.add(tail);
        }
        return statements;
    }

}
