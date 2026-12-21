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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.thingsboard.server.service.install.DatabaseSchemaService;
import org.thingsboard.server.service.install.InstallScripts;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

@Slf4j
public abstract class MySqlAbstractDatabaseSchemaService implements DatabaseSchemaService {

    protected static final String SQL_DIR = "sql";
    protected static final String MYSQL_SUBDIR = "mysql";

    @Value("${spring.datasource.url}")
    protected String dbUrl;

    @Value("${spring.datasource.username}")
    protected String dbUserName;

    @Value("${spring.datasource.password}")
    protected String dbPassword;

    @Autowired
    protected InstallScripts installScripts;

    private final String schemaSql;
    private final String schemaIdxSql;

    protected MySqlAbstractDatabaseSchemaService(String schemaSql, String schemaIdxSql) {
        this.schemaSql = schemaSql;
        this.schemaIdxSql = schemaIdxSql;
    }

    @Override
    public void createDatabaseSchema() throws Exception {
        this.createDatabaseSchema(true);
    }

    @Override
    public void createDatabaseSchema(boolean createIndexes) throws Exception {
        log.info("Installing MySQL database schema part: {}", schemaSql);
        executeQueryFromFile(schemaSql);
        if (createIndexes) {
            this.createDatabaseIndexes();
        }
    }

    @Override
    public void createDatabaseIndexes() throws Exception {
        if (schemaIdxSql != null) {
            log.info("Installing MySQL database schema indexes part: {}", schemaIdxSql);
            executeQueryFromFile(schemaIdxSql);
        }
    }

    protected void executeQueryFromFile(String fileName) throws Exception {
        try (Connection conn = DriverManager.getConnection(dbUrl, dbUserName, dbPassword)) {
            executeSqlResource(fileName, conn);
        }
    }

    protected void executeSqlResource(String fileName, Connection conn) throws Exception {
        Path externalFile = null;
        if (installScripts != null) {
            try {
                Path candidate = Paths.get(installScripts.getDataDir(), SQL_DIR, MYSQL_SUBDIR, fileName);
                if (Files.exists(candidate)) {
                    externalFile = candidate;
                }
            } catch (RuntimeException ignored) {
                // Fall back to classpath resource below
            }
        }
        if (externalFile != null) {
            MySqlScriptUtils.execute(externalFile, conn);
            return;
        }
        ClassPathResource resource = new ClassPathResource(SQL_DIR + "/" + MYSQL_SUBDIR + "/" + fileName);
        try (InputStream is = resource.getInputStream()) {
            MySqlScriptUtils.execute(is, conn);
        }
    }

    protected void executeQuery(String query) {
        try (Connection conn = DriverManager.getConnection(dbUrl, dbUserName, dbPassword);
             Statement st = conn.createStatement()) {
            st.execute(query); //NOSONAR
            log.info("Successfully executed MySQL query: {}", query);
        } catch (SQLException e) {
            log.error("Failed to execute MySQL query: {} due to: {}", query, e.getMessage());
            throw new RuntimeException("Failed to execute query: " + query, e);
        }
    }

}
