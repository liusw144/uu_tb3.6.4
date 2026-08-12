/**
 * Copyright © 2016-2024 The Thingsboard Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package org.thingsboard.server.service.install;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.concurrent.TimeUnit;

final class MySqlScriptUtils {

    private MySqlScriptUtils() {
    }

    static void execute(Path sqlFile, Connection connection) throws Exception {
        String script = new String(Files.readAllBytes(sqlFile), StandardCharsets.UTF_8);
        for (String statementText : script.split("(?m)^\\s*-- STATEMENT --\\s*$")) {
            String statement = statementText.trim();
            if (statement.isEmpty()) {
                continue;
            }
            try (Statement st = connection.createStatement()) {
                st.setQueryTimeout((int) TimeUnit.HOURS.toSeconds(3));
                st.execute(statement);
            }
        }
    }
}
