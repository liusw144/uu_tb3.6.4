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
        ensureCustomProductSchema(connection);
        normalizeMySqlBooleanColumns(connection);
        ensureTsKvDictionaryAutoIncrement(connection);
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

    private void ensureCustomProductSchema(Connection connection) {
        executeDdl(connection, "CREATE TABLE IF NOT EXISTS yys_product (" +
                "prod_id BIGINT NOT NULL, prod_name VARCHAR(255), prod_company VARCHAR(255), prod_model VARCHAR(255), " +
                "prod_kind VARCHAR(255), prod_type VARCHAR(255), net_type VARCHAR(255), net_connect_type VARCHAR(255), " +
                "transport_protocol VARCHAR(255), prod_desc VARCHAR(255), prod_pic VARCHAR(255), created_by VARCHAR(255), " +
                "created_time BIGINT, updated_by VARCHAR(255), updated_time BIGINT, publish_staus VARCHAR(255), " +
                "cert_way VARCHAR(255), remark VARCHAR(255), customer_id VARCHAR(36), tenant_id VARCHAR(36), " +
                "PRIMARY KEY (prod_id))");
        executeDdl(connection, "CREATE TABLE IF NOT EXISTS yys_product_kind (" +
                "prod_kind_id BIGINT NOT NULL, kind_name VARCHAR(255), root_level INT, father_kind VARCHAR(255), " +
                "kind_idx INT, updated_by VARCHAR(255), updated_time BIGINT, created_by VARCHAR(255), " +
                "created_time BIGINT, remark VARCHAR(255), PRIMARY KEY (prod_kind_id))");
        executeDdl(connection, "CREATE TABLE IF NOT EXISTS yys_product_manufactor (" +
                "prod_manufactor_id BIGINT NOT NULL, company_name VARCHAR(255), company_address VARCHAR(255), " +
                "company_contact VARCHAR(255), contact_phone VARCHAR(255), contact_wechat VARCHAR(255), " +
                "company_desc VARCHAR(255), updated_by VARCHAR(255), updated_time BIGINT, created_by VARCHAR(255), " +
                "created_time BIGINT, remark VARCHAR(255), PRIMARY KEY (prod_manufactor_id))");
        addColumnIfMissing(connection, "device", "prod_id", "VARCHAR(36) NULL");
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

    private String[] columnAttributes(Connection connection, String table, String column) {
        try (java.sql.PreparedStatement ps = connection.prepareStatement(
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

    private void ensureTsKvDictionaryAutoIncrement(Connection connection) {
        if (!columnExists(connection, "ts_kv_dictionary", "key_id")) {
            return;
        }
        createIndexIfMissing(connection, "ts_kv_dictionary", "ts_kv_dictionary_key_id_unq", "key_id", true);
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE ts_kv_dictionary MODIFY COLUMN key_id INT NOT NULL AUTO_INCREMENT");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to enable MySQL auto increment for ts_kv_dictionary.key_id", e);
        }
    }

    private void executeDdl(Connection connection, String sql) {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to ensure MySQL schema using: " + sql, e);
        }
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
        ensureMySqlTextCapacity(connection);
        refreshMySqlViewsAndFunctions(connection);
        createIndexIfMissing(connection, "notification", "idx_notification_delivery_method_recipient_id_created_time",
                "delivery_method, recipient_id, created_time");
        createIndexIfMissing(connection, "notification", "idx_notification_delivery_method_recipient_id_unread",
                "delivery_method, recipient_id, status");
    }

    private void refreshMySqlViewsAndFunctions(Connection connection) {
        try {
            Path functionsFile = Paths.get(installScripts.getDataDir(), "sql", "schema-views-and-functions.sql");
            loadSql(functionsFile, connection);
        } catch (Exception e) {
            throw new RuntimeException("Failed to refresh MySQL views and alarm functions", e);
        }
    }

    private void ensureMySqlTextCapacity(Connection connection) {
        String[][] mediumTextColumns = {
                {"asset_profile", "image"}, {"audit_log", "action_data"},
                {"audit_log", "action_failure_details"}, {"dashboard", "assigned_customers"},
                {"dashboard", "image"}, {"device_profile", "image"},
                {"notification_request", "info"}, {"rule_node_state", "state_data"},
                {"widget_type", "image"}, {"widgets_bundle", "image"}
        };
        String[][] longTextColumns = {
                {"admin_settings", "json_value"}, {"alarm", "additional_info"},
                {"alarm", "propagate_relation_types"}, {"asset", "additional_info"},
                {"asset_profile", "description"}, {"attribute_kv", "str_v"},
                {"component_descriptor", "configuration_descriptor"}, {"customer", "additional_info"},
                {"customer", "address"}, {"customer", "address2"},
                {"dashboard", "configuration"}, {"device", "additional_info"},
                {"device_credentials", "credentials_value"}, {"device_profile", "description"},
                {"edge", "additional_info"}, {"edge_event", "body"},
                {"entity_view", "keys"}, {"entity_view", "additional_info"},
                {"error_event", "service_id"}, {"error_event", "e_method"},
                {"error_event", "e_error"}, {"lc_event", "service_id"},
                {"lc_event", "e_type"}, {"lc_event", "e_error"},
                {"notification_request", "template"}, {"notification_template", "configuration"},
                {"notification_target", "configuration"}, {"oauth2_client_registration_info", "additional_info"},
                {"oauth2_client_registration_template", "additional_info"},
                {"oauth2_client_registration_template", "comment"},
                {"oauth2_registration", "additional_info"}, {"ota_package", "additional_info"},
                {"queue", "additional_info"}, {"relation", "additional_info"},
                {"resource", "descriptor"}, {"resource", "etag"},
                {"rpc", "additional_info"}, {"rpc", "request"}, {"rpc", "response"},
                {"rule_chain", "additional_info"}, {"rule_chain", "configuration"},
                {"rule_chain_debug_event", "service_id"}, {"rule_chain_debug_event", "e_message"},
                {"rule_chain_debug_event", "e_error"}, {"rule_node", "additional_info"},
                {"rule_node", "configuration"}, {"rule_node_debug_event", "service_id"},
                {"rule_node_debug_event", "e_type"}, {"rule_node_debug_event", "e_entity_type"},
                {"rule_node_debug_event", "e_msg_type"}, {"rule_node_debug_event", "e_data_type"},
                {"rule_node_debug_event", "e_relation_type"}, {"rule_node_debug_event", "e_data"},
                {"rule_node_debug_event", "e_metadata"}, {"rule_node_debug_event", "e_error"},
                {"stats_event", "service_id"}, {"tb_user", "additional_info"},
                {"tenant", "additional_info"}, {"tenant", "address"}, {"tenant", "address2"},
                {"tenant_profile", "description"}, {"ts_kv", "str_v"},
                {"ts_kv_latest", "str_v"}, {"user_auth_settings", "two_fa_settings"},
                {"user_credentials", "additional_info"}
        };
        for (String[] column : mediumTextColumns) {
            ensureTextColumn(connection, column[0], column[1], "MEDIUMTEXT");
        }
        for (String[] column : longTextColumns) {
            ensureTextColumn(connection, column[0], column[1], "LONGTEXT");
        }
    }

    private void ensureTextColumn(Connection connection, String table, String column, String targetType) {
        String dataType = columnType(connection, table, column);
        if (dataType == null || textCapacity(dataType) >= textCapacity(targetType)) {
            return;
        }
        String[] attributes = columnAttributes(connection, table, column);
        String nullability = "NO".equals(attributes[0]) ? " NOT NULL" : " NULL";
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE `" + table + "` MODIFY COLUMN `" + column + "` " +
                    targetType + nullability);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to convert MySQL column " + table + "." + column +
                    " to " + targetType, e);
        }
    }

    private int textCapacity(String dataType) {
        switch (dataType.toLowerCase()) {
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
