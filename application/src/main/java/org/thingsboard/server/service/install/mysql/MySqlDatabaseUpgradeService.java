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
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.service.install.DatabaseEntitiesUpgradeService;
import org.thingsboard.server.service.install.InstallScripts;
import org.thingsboard.server.service.install.update.DefaultDataUpdateService;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.function.Consumer;

@Service
@Profile("install")
@MySqlDao
@Slf4j
public class MySqlDatabaseUpgradeService implements DatabaseEntitiesUpgradeService {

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
                updateSchema("3.6.0", 3006000, "3.6.1", 3006001, this::ensureMySql361Baseline);
                break;
            case "3.6.1":
                updateSchema("3.6.1", 3006001, "3.6.2", 3006002, connection -> {
                    ensureMySql361Baseline(connection);
                    ensureMySql362Schema(connection);
                    try {
                        Path saveAttributesNodeUpdateFile = Paths.get(installScripts.getDataDir(), "upgrade", "mysql", "3.6.1", "save_attributes_node_update.sql");
                        MySqlScriptUtils.execute(saveAttributesNodeUpdateFile, connection);
                    } catch (Exception e) {
                        log.warn("Failed to execute MySQL update script for save attributes rule nodes due to: ", e);
                    }
                    createIndexIfMissing(connection, "asset", "idx_asset_profile_id", "tenant_id, asset_profile_id");
                });
                break;
            case "3.6.2":
                updateSchema("3.6.2", 3006002, "3.6.3", 3006003, connection -> {
                    ensureMySql361Baseline(connection);
                    ensureMySql362Schema(connection);
                    ensureMySql363Schema(connection);
                });
                break;
            case "3.6.3":
                updateSchema("3.6.3", 3006003, "3.6.4", 3006004, connection -> {
                    ensureMySql361Baseline(connection);
                    ensureMySql362Schema(connection);
                    ensureMySql363Schema(connection);
                    ensureMySql364Schema(connection);
                });
                break;
            default:
                throw new RuntimeException("Unable to upgrade MySQL database, unsupported fromVersion: " + fromVersion);
        }
    }

    private void updateSchema(String oldVersionStr, int oldVersion, String newVersionStr, int newVersion, Consumer<Connection> additionalAction) {
        try (Connection conn = DriverManager.getConnection(dbUrl, dbUserName, dbPassword)) {
            log.info("Updating MySQL schema from {} to {} ...", oldVersionStr, newVersionStr);
            if (isOldSchema(conn, oldVersion)) {
                Path schemaUpdateFile = Paths.get(installScripts.getDataDir(), "upgrade", "mysql", oldVersionStr, SCHEMA_UPDATE_SQL);
                if (Files.exists(schemaUpdateFile)) {
                    MySqlScriptUtils.execute(schemaUpdateFile, conn);
                }
                if (additionalAction != null) {
                    additionalAction.accept(conn);
                }
                try (Statement st = conn.createStatement()) {
                    st.execute("UPDATE tb_schema_settings SET schema_version = " + newVersion);
                }
                log.info("MySQL schema updated to version {}", newVersionStr);
            } else {
                log.info("Skip MySQL schema re-update to version {}. Use env flag 'SKIP_SCHEMA_VERSION_CHECK' to force the re-update.", newVersionStr);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed updating MySQL schema from " + oldVersionStr + " to " + newVersionStr, e);
        }
    }

    private void ensureMySql361Baseline(Connection connection) {
        migrateResourceTable(connection);
        normalizeMySqlBooleanColumns(connection);
        ensureTsKvDictionaryAutoIncrement(connection);
        addColumnIfMissing(connection, "widget_type", "tags", "TEXT NULL");
        addColumnIfMissing(connection, "widgets_bundle", "widgets_bundle_order", "INT NULL");
        addColumnIfMissing(connection, "api_usage_state", "tbel_exec", "VARCHAR(32) NULL");
        try (Statement st = connection.createStatement()) {
            st.execute("UPDATE api_usage_state SET tbel_exec = js_exec WHERE tbel_exec IS NULL");
        } catch (SQLException e) {
            log.debug("Optional MySQL 3.6.1 baseline update skipped: {}", e.getMessage());
        }
        createIndexIfMissing(connection, "notification", "idx_notification_notification_request_id", "request_id");
        createIndexIfMissing(connection, "notification_request", "idx_notification_request_tenant_id", "tenant_id");
        createIndexIfMissing(connection, "resource", "idx_resource_etag", "tenant_id, etag(150)");
        createIndexIfMissing(connection, "resource", "idx_resource_type_public_resource_key", "resource_type, public_resource_key");
        createIndexIfMissing(connection, "edge_event", "idx_edge_event_tenant_id_edge_id_created_time", "tenant_id, edge_id, created_time");
    }

    private void ensureMySql362Schema(Connection connection) {
        addColumnIfMissing(connection, "rule_node", "queue_name", "VARCHAR(255) NULL");
        addColumnIfMissing(connection, "component_descriptor", "has_queue_name", "TINYINT(1) DEFAULT 0");
        createIndexIfMissing(connection, "rule_node", "idx_rule_node_type_id_configuration_version", "type, id, configuration_version");
        if (columnExists(connection, "user_settings", "settings")) {
            String type = columnType(connection, "user_settings", "settings");
            if (type != null && !"json".equals(type)) {
                executeDdl(connection, "ALTER TABLE user_settings MODIFY COLUMN settings JSON NULL");
            }
        }
    }

    private void ensureMySql363Schema(Connection connection) {
        addColumnIfMissing(connection, "notification", "delivery_method", "VARCHAR(50) NOT NULL DEFAULT 'WEB'");
    }

    private void ensureMySql364Schema(Connection connection) {
        ensureMySqlTextCapacity(connection);
        refreshMySqlViews(connection);
        createIndexIfMissing(connection, "notification", "idx_notification_delivery_method_recipient_id_created_time",
                "delivery_method, recipient_id, created_time");
        createIndexIfMissing(connection, "notification", "idx_notification_delivery_method_recipient_id_unread",
                "delivery_method, recipient_id, status");
        createIndexIfMissing(connection, "ts_kv", "idx_ts_kv_ts", "ts");
    }

    private void refreshMySqlViews(Connection connection) {
        try {
            Path externalFile = Paths.get(installScripts.getDataDir(), "sql", "mysql", MySqlEntityDatabaseSchemaService.SCHEMA_VIEWS_SQL);
            if (Files.exists(externalFile)) {
                MySqlScriptUtils.execute(externalFile, connection);
                return;
            }
            ClassPathResource resource = new ClassPathResource("sql/mysql/" + MySqlEntityDatabaseSchemaService.SCHEMA_VIEWS_SQL);
            try (InputStream is = resource.getInputStream()) {
                MySqlScriptUtils.execute(is, connection);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to refresh MySQL views", e);
        }
    }

    private void migrateResourceTable(Connection connection) {
        addColumnIfMissing(connection, "resource", "descriptor", "LONGTEXT NULL");
        addColumnIfMissing(connection, "resource", "preview", "LONGBLOB NULL");
        addColumnIfMissing(connection, "resource", "external_id", "VARCHAR(36) NULL");
        addColumnIfMissing(connection, "resource", "is_public", "TINYINT(1) DEFAULT 1");
        addColumnIfMissing(connection, "resource", "public_resource_key", "VARCHAR(32) NULL");
        String dataType = columnType(connection, "resource", "data");
        try (Statement statement = connection.createStatement()) {
            if (dataType == null) {
                addColumnIfMissing(connection, "resource", "data", "LONGBLOB NULL");
            } else if (!dataType.contains("blob")) {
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
        createIndexIfMissing(connection, "resource", "resource_public_key_unq_key", "public_resource_key", true);
    }

    private void normalizeMySqlBooleanColumns(Connection connection) {
        String[][] columns = {
                {"alarm", "propagate"}, {"alarm", "propagate_to_owner"}, {"alarm", "propagate_to_tenant"},
                {"alarm", "acknowledged"}, {"alarm", "cleared"}, {"asset_profile", "is_default"},
                {"attribute_kv", "bool_v"}, {"component_descriptor", "has_queue_name"},
                {"dashboard", "mobile_hide"}, {"device_profile", "is_default"}, {"lc_event", "e_success"},
                {"notification_rule", "enabled"}, {"oauth2_client_registration_info", "enabled"},
                {"oauth2_client_registration_info", "allow_user_creation"},
                {"oauth2_client_registration_info", "activate_user"},
                {"oauth2_client_registration_info", "basic_always_full_screen"},
                {"oauth2_client_registration_info", "custom_send_token"},
                {"oauth2_client_registration_template", "basic_always_full_screen"}, {"oauth2_params", "enabled"},
                {"oauth2_registration", "allow_user_creation"}, {"oauth2_registration", "activate_user"},
                {"oauth2_registration", "basic_always_full_screen"}, {"oauth2_registration", "custom_send_token"},
                {"queue", "consumer_per_partition"}, {"resource", "is_public"}, {"rule_chain", "root"},
                {"rule_chain", "debug_mode"}, {"rule_node", "debug_mode"}, {"rule_node", "singleton_mode"},
                {"tenant_profile", "is_default"}, {"tenant_profile", "isolated_tb_core"},
                {"tenant_profile", "isolated_tb_rule_engine"}, {"ts_kv", "bool_v"},
                {"ts_kv_latest", "bool_v"}, {"user_credentials", "enabled"}, {"widget_type", "deprecated"}
        };
        for (String[] column : columns) {
            normalizeMySqlBooleanColumn(connection, column[0], column[1]);
        }
    }

    private void normalizeMySqlBooleanColumn(Connection connection, String table, String column) {
        String dataType = columnType(connection, table, column);
        if (dataType == null || "tinyint".equals(dataType)) {
            return;
        }
        String[] attributes = columnAttributes(connection, table, column);
        String identifier = "`" + column + "`";
        try (Statement statement = connection.createStatement()) {
            statement.execute("UPDATE `" + table + "` SET " + identifier + " = CASE " +
                    "WHEN LOWER(CAST(" + identifier + " AS CHAR)) IN ('1', 't', 'true') THEN '1' " +
                    "WHEN LOWER(CAST(" + identifier + " AS CHAR)) IN ('0', 'f', 'false') THEN '0' " +
                    "ELSE " + identifier + " END");
            String nullability = "NO".equals(attributes[0]) ? " NOT NULL" : " NULL";
            String defaultValue = "";
            if (attributes[1] != null) {
                defaultValue = " DEFAULT " + ("1".equals(attributes[1]) || "t".equalsIgnoreCase(attributes[1])
                        || "true".equalsIgnoreCase(attributes[1]) ? "1" : "0");
            }
            statement.execute("ALTER TABLE `" + table + "` MODIFY COLUMN " + identifier +
                    " TINYINT(1)" + nullability + defaultValue);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to normalize MySQL boolean column " + table + "." + column, e);
        }
    }

    private void ensureMySqlTextCapacity(Connection connection) {
        String[][] columns = {
                {"admin_settings", "json_value", "LONGTEXT"},
                {"dashboard", "configuration", "LONGTEXT"},
                {"rule_chain", "configuration", "LONGTEXT"},
                {"rule_node", "configuration", "LONGTEXT"},
                {"widget_type", "descriptor", "LONGTEXT"},
                {"entity_view", "keys", "LONGTEXT"},
                {"attribute_kv", "str_v", "LONGTEXT"},
                {"ts_kv", "str_v", "LONGTEXT"},
                {"ts_kv_latest", "str_v", "LONGTEXT"},
                {"resource", "descriptor", "LONGTEXT"},
                {"resource", "etag", "LONGTEXT"}
        };
        for (String[] spec : columns) {
            String current = columnType(connection, spec[0], spec[1]);
            if (current != null && textCapacity(current) < textCapacity(spec[2])) {
                String[] attrs = columnAttributes(connection, spec[0], spec[1]);
                String nullability = "NO".equals(attrs[0]) ? " NOT NULL" : " NULL";
                executeDdl(connection, "ALTER TABLE `" + spec[0] + "` MODIFY COLUMN `" + spec[1] + "` " + spec[2] + nullability);
            }
        }
        String entityNameType = columnType(connection, "audit_log", "entity_name");
        if ("varchar".equals(entityNameType)) {
            executeDdl(connection, "ALTER TABLE audit_log MODIFY COLUMN entity_name VARCHAR(1024) NULL");
        }
    }

    private int textCapacity(String dataType) {
        switch (dataType.toLowerCase(Locale.ROOT)) {
            case "tinytext":
                return 1;
            case "text":
                return 2;
            case "mediumtext":
                return 3;
            case "longtext":
                return 4;
            default:
                return 0;
        }
    }

    private void ensureTsKvDictionaryAutoIncrement(Connection connection) {
        if (!columnExists(connection, "ts_kv_dictionary", "key_id")) {
            return;
        }
        createIndexIfMissing(connection, "ts_kv_dictionary", "ts_kv_dictionary_key_id_unq", "key_id", true);
        executeDdl(connection, "ALTER TABLE ts_kv_dictionary MODIFY COLUMN key_id INT NOT NULL AUTO_INCREMENT");
    }

    private void executeDdl(Connection connection, String sql) {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to execute MySQL DDL: " + sql, e);
        }
    }

    private void addColumnIfMissing(Connection connection, String table, String column, String definition) {
        if (!columnExists(connection, table, column)) {
            executeDdl(connection, "ALTER TABLE `" + table + "` ADD COLUMN `" + column + "` " + definition);
        }
    }

    private boolean columnExists(Connection connection, String table, String column) {
        return columnType(connection, table, column) != null;
    }

    private String columnType(Connection connection, String table, String column) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT DATA_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?")) {
            ps.setString(1, table);
            ps.setString(2, column);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1).toLowerCase(Locale.ROOT) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to inspect MySQL column " + table + "." + column, e);
        }
    }

    private String[] columnAttributes(Connection connection, String table, String column) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT IS_NULLABLE, COLUMN_DEFAULT FROM information_schema.COLUMNS " +
                        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?")) {
            ps.setString(1, table);
            ps.setString(2, column);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new String[]{rs.getString(1), rs.getString(2)};
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to inspect MySQL column attributes " + table + "." + column, e);
        }
        return new String[]{"YES", null};
    }

    private void createIndexIfMissing(Connection connection, String table, String index, String columns) {
        createIndexIfMissing(connection, table, index, columns, false);
    }

    private void createIndexIfMissing(Connection connection, String table, String index, String columns, boolean unique) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?")) {
            ps.setString(1, table);
            ps.setString(2, index);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getInt(1) == 0) {
                    try (Statement st = connection.createStatement()) {
                        st.execute("CREATE " + (unique ? "UNIQUE " : "") + "INDEX " + index + " ON " + table + "(" + columns + ")");
                    }
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to ensure MySQL index " + index, e);
        }
    }

    protected boolean isOldSchema(Connection conn, long fromVersion) {
        if (DefaultDataUpdateService.getEnv("SKIP_SCHEMA_VERSION_CHECK", false)) {
            log.info("Skipped DB schema version check due to SKIP_SCHEMA_VERSION_CHECK set to true!");
            return true;
        }
        boolean isOldSchema = true;
        try (Statement statement = conn.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS tb_schema_settings (schema_version bigint NOT NULL, PRIMARY KEY (schema_version)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
            try (ResultSet resultSet = statement.executeQuery("SELECT schema_version FROM tb_schema_settings")) {
                if (resultSet.next()) {
                    isOldSchema = resultSet.getLong(1) <= fromVersion;
                } else {
                    statement.execute("INSERT INTO tb_schema_settings (schema_version) VALUES (" + fromVersion + ")");
                }
            }
        } catch (SQLException e) {
            log.info("Failed to check current MySQL schema due to: {}", e.getMessage());
        }
        return isOldSchema;
    }

}
