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
package org.thingsboard.server.service.install.mysql;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Slf4j
public final class MySqlScriptUtils {

    private static final int MYSQL_ERR_DUP_KEYNAME = 1061;
    private static final int MYSQL_ERR_DUP_KEY = 1022;
    private static final int MYSQL_ERR_FK_DUP_NAME = 1826;

    private MySqlScriptUtils() {
    }

    public static void execute(Path sqlFile, Connection connection) throws Exception {
        String script = Files.readString(sqlFile, StandardCharsets.UTF_8);
        executeScript(script, connection);
    }

    public static void execute(InputStream inputStream, Connection connection) throws Exception {
        String script = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        executeScript(script, connection);
    }

    public static void executeScript(String script, Connection connection) throws SQLException {
        for (String statementText : script.split("(?m)^\\s*-- STATEMENT --\\s*$")) {
            String statement = stripLeadingComments(statementText).trim();
            if (statement.isEmpty()) {
                continue;
            }
            if (statement.endsWith(";")) {
                statement = statement.substring(0, statement.length() - 1).trim();
            }
            if (statement.isEmpty()) {
                continue;
            }
            try (Statement st = connection.createStatement()) {
                st.setQueryTimeout((int) TimeUnit.HOURS.toSeconds(3));
                st.execute(statement);
            } catch (SQLException e) {
                if (isIdempotentDuplicateObjectError(statement, e)) {
                    log.debug("Ignoring already-existing MySQL DDL object for statement [{}]: {}", statement, e.getMessage());
                    continue;
                }
                throw e;
            }
        }
    }

    private static boolean isIdempotentDuplicateObjectError(String statement, SQLException e) {
        int code = e.getErrorCode();
        String upper = statement.toUpperCase(Locale.ROOT);
        if (code == MYSQL_ERR_DUP_KEYNAME && (upper.startsWith("CREATE INDEX") || upper.startsWith("CREATE UNIQUE INDEX"))) {
            return true;
        }
        return (code == MYSQL_ERR_FK_DUP_NAME || code == MYSQL_ERR_DUP_KEY)
                && upper.startsWith("ALTER TABLE")
                && upper.contains("ADD CONSTRAINT")
                && upper.contains("FOREIGN KEY");
    }

    private static String stripLeadingComments(String sql) {
        String[] lines = sql.split("\\R");
        StringBuilder sb = new StringBuilder();
        boolean started = false;
        for (String line : lines) {
            String trimmed = line.trim();
            if (!started) {
                if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                    continue;
                }
                started = true;
            }
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

}
