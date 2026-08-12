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

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.thingsboard.server.service.install.update.DefaultDataUpdateService;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.function.Consumer;

@Service
@Profile("install")
@Slf4j
public class SqlDatabaseUpgradeService implements DatabaseEntitiesUpgradeService {

    private static final String SCHEMA_UPDATE_SQL = "schema_update.sql";

    @Value("${spring.datasource.url}")
    private String dbUrl;

    @Value("${spring.datasource.username}")
    private String dbUserName;

    @Value("${spring.datasource.password}")
    private String dbPassword;

    @Autowired
    private InstallScripts installScripts;

    @Override
    public void upgradeDatabase(String fromVersion) throws Exception {
        switch (fromVersion) {
            case "3.6.0":
                updateSchema("3.6.0", 3006000, "3.6.1", 3006001, null);
                break;
            case "3.6.1":
                updateSchema("3.6.1", 3006001, "3.6.2", 3006002, connection -> {
                    ensureMySql361Baseline(connection);
                    ensureMySql362Schema(connection);
                    try {
                        Path saveAttributesNodeUpdateFile = Paths.get(installScripts.getDataDir(), "upgrade", "3.6.1", "save_attributes_node_update.sql");
                        loadSql(saveAttributesNodeUpdateFile, connection);
                    } catch (Exception e) {
                        log.warn("Failed to execute update script for save attributes rule nodes due to: ", e);
                    }
                    try {
                        createIndexIfMissing(connection, "asset", "idx_asset_profile_id", "tenant_id, asset_profile_id");
                    } catch (Exception e) {
                    }
                });
                break;
            case "3.6.2":
                updateSchema("3.6.2", 3006002, "3.6.3", 3006003, this::ensureMySql363Schema);
                break;
            case "3.6.3":
                updateSchema("3.6.3", 3006003, "3.6.4", 3006004, this::ensureMySql364Schema);
                break;
            default:
                throw new RuntimeException("Unable to upgrade SQL database, unsupported fromVersion: " + fromVersion);
        }
    }

    private void updateSchema(String oldVersionStr, int oldVersion, String newVersionStr, int newVersion, Consumer<Connection> additionalAction) {
        try (Connection conn = DriverManager.getConnection(dbUrl, dbUserName, dbPassword)) {
            log.info("Updating schema ...");
            if (isOldSchema(conn, oldVersion)) {
                Path schemaUpdateFile = Paths.get(installScripts.getDataDir(), "upgrade", oldVersionStr, SCHEMA_UPDATE_SQL);
                loadSql(schemaUpdateFile, conn);
                if (additionalAction != null) {
                    additionalAction.accept(conn);
                }
                conn.createStatement().execute("UPDATE tb_schema_settings SET schema_version = " + newVersion + ";");
                log.info("Schema updated to version {}", newVersionStr);
            } else {
                log.info("Skip schema re-update to version {}. Use env flag 'SKIP_SCHEMA_VERSION_CHECK' to force the re-update.", newVersionStr);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed updating MySQL schema from " + oldVersionStr + " to " + newVersionStr, e);
        }
    }

    private void loadSql(Path sqlFile, Connection conn) throws Exception {
        MySqlScriptUtils.execute(sqlFile, conn);
    }

    private void ensureMySql361Baseline(Connection connection) {
        migrateResourceTable(connection);
        addColumnIfMissing(connection, "widget_type", "tags", "TEXT NULL");
        addColumnIfMissing(connection, "widgets_bundle", "widgets_bundle_order", "INT NULL");
        addColumnIfMissing(connection, "api_usage_state", "tbel_exec", "VARCHAR(32) NULL");
        try {
            connection.createStatement().execute("UPDATE api_usage_state SET tbel_exec = js_exec WHERE tbel_exec IS NULL");
        } catch (SQLException e) {
            log.debug("Optional MySQL 3.6.1 baseline update was skipped: {}", e.getMessage());
        }
        createIndexIfMissing(connection, "resource", "idx_resource_etag", "tenant_id, etag(150)");
        createIndexIfMissing(connection, "resource", "idx_resource_type_public_resource_key", "resource_type, public_resource_key");
        createIndexIfMissing(connection, "edge_event", "idx_edge_event_tenant_id_edge_id_created_time", "tenant_id, edge_id, created_time");
    }

    private void migrateResourceTable(Connection connection) {
        addColumnIfMissing(connection, "resource", "descriptor", "TEXT NULL");
        addColumnIfMissing(connection, "resource", "preview", "LONGBLOB NULL");
        addColumnIfMissing(connection, "resource", "external_id", "VARCHAR(36) NULL");
        addColumnIfMissing(connection, "resource", "is_public", "TINYINT(1) DEFAULT 1");
        addColumnIfMissing(connection, "resource", "public_resource_key", "VARCHAR(32) NULL");
        String dataType = columnType(connection, "resource", "data");
        try (Statement statement = connection.createStatement()) {
            if (dataType == null) {
                addColumnIfMissing(connection, "resource", "data", "LONGBLOB NULL");
            }
            if (dataType != null && !"blob".equals(dataType) && !"longblob".equals(dataType)
                    && !"mediumblob".equals(dataType) && !"tinyblob".equals(dataType)) {
                if (!columnExists(connection, "resource", "base64_data")) {
                    statement.execute("ALTER TABLE resource CHANGE COLUMN data base64_data LONGTEXT");
                }
                addColumnIfMissing(connection, "resource", "data", "LONGBLOB NULL");
                statement.execute("UPDATE resource SET data = FROM_BASE64(base64_data) WHERE base64_data IS NOT NULL");
                statement.execute("ALTER TABLE resource DROP COLUMN base64_data");
            }
            statement.execute("UPDATE resource SET public_resource_key = REPLACE(UUID(), '-', '') " +
                    "WHERE resource_type = 'IMAGE' AND public_resource_key IS NULL");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to migrate MySQL resource binary data", e);
        }
        createIndexIfMissing(connection, "resource", "resource_public_resource_key_unq", "public_resource_key", true);
    }

    private void ensureMySql362Schema(Connection connection) {
        addColumnIfMissing(connection, "rule_node", "queue_name", "VARCHAR(255) NULL");
        addColumnIfMissing(connection, "component_descriptor", "has_queue_name", "TINYINT(1) DEFAULT 0");
        createIndexIfMissing(connection, "rule_node", "idx_rule_node_type_id_configuration_version", "type, id, configuration_version");
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE user_settings MODIFY COLUMN settings JSON NULL");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to convert user_settings.settings to MySQL JSON", e);
        }
    }

    private void ensureMySql363Schema(Connection connection) {
        addColumnIfMissing(connection, "notification", "delivery_method", "VARCHAR(50) NOT NULL DEFAULT 'WEB'");
    }

    private void ensureMySql364Schema(Connection connection) {
        createIndexIfMissing(connection, "notification", "idx_notification_delivery_method_recipient_id_created_time",
                "delivery_method, recipient_id, created_time");
        createIndexIfMissing(connection, "notification", "idx_notification_delivery_method_recipient_id_unread",
                "delivery_method, recipient_id, status");
    }

    private void addColumnIfMissing(Connection connection, String table, String column, String definition) {
        if (!columnExists(connection, table, column)) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            } catch (SQLException e) {
                throw new RuntimeException("Failed to ensure MySQL column " + table + "." + column, e);
            }
        }
    }

    private boolean columnExists(Connection connection, String table, String column) {
        return columnType(connection, table, column) != null;
    }

    private String columnType(Connection connection, String table, String column) {
        try (java.sql.PreparedStatement ps = connection.prepareStatement(
                "SELECT DATA_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?")) {
            ps.setString(1, table);
            ps.setString(2, column);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1).toLowerCase() : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to inspect MySQL column " + table + "." + column, e);
        }
    }

    private void createIndexIfMissing(Connection connection, String table, String index, String columns) {
        createIndexIfMissing(connection, table, index, columns, false);
    }

    private void createIndexIfMissing(Connection connection, String table, String index, String columns, boolean unique) {
        try (java.sql.PreparedStatement ps = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?")) {
            ps.setString(1, table);
            ps.setString(2, index);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getInt(1) == 0) {
                    connection.createStatement().execute("CREATE " + (unique ? "UNIQUE " : "") + "INDEX " + index + " ON " + table + "(" + columns + ")");
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to ensure MySQL index " + index, e);
        }
    }

    protected void printWarnings(Statement statement) throws SQLException {
        SQLWarning warnings = statement.getWarnings();
        if (warnings != null) {
            log.info("{}", warnings.getMessage());
            SQLWarning nextWarning = warnings.getNextWarning();
            while (nextWarning != null) {
                log.info("{}", nextWarning.getMessage());
                nextWarning = nextWarning.getNextWarning();
            }
        }
    }

    protected boolean isOldSchema(Connection conn, long fromVersion) {
        if (DefaultDataUpdateService.getEnv("SKIP_SCHEMA_VERSION_CHECK", false)) {
            log.info("Skipped DB schema version check due to SKIP_SCHEMA_VERSION_CHECK set to true!");
            return true;
        }
        boolean isOldSchema = true;
        try {
            Statement statement = conn.createStatement();
            statement.execute("CREATE TABLE IF NOT EXISTS tb_schema_settings ( schema_version bigint NOT NULL, CONSTRAINT tb_schema_settings_pkey PRIMARY KEY (schema_version));");
            Thread.sleep(1000);
            ResultSet resultSet = statement.executeQuery("SELECT schema_version FROM tb_schema_settings;");
            if (resultSet.next()) {
                isOldSchema = resultSet.getLong(1) <= fromVersion;
            } else {
                resultSet.close();
                statement.execute("INSERT INTO tb_schema_settings (schema_version) VALUES (" + fromVersion + ")");
            }
            statement.close();
        } catch (InterruptedException | SQLException e) {
            log.info("Failed to check current MySQL schema due to: {}", e.getMessage());
        }
        return isOldSchema;
    }
}
