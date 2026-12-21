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
package org.thingsboard.server.dao.util;

import java.util.Locale;

public enum SqlDatabaseType {

    POSTGRES("postgres", "org.postgresql.Driver", "org.thingsboard.server.dao.ThingsboardPostgreSQLDialect"),
    MYSQL("mysql", "com.mysql.cj.jdbc.Driver", "org.thingsboard.server.dao.ThingsboardMySQLDialect");

    private final String value;
    private final String defaultDriverClassName;
    private final String defaultHibernateDialect;

    SqlDatabaseType(String value, String defaultDriverClassName, String defaultHibernateDialect) {
        this.value = value;
        this.defaultDriverClassName = defaultDriverClassName;
        this.defaultHibernateDialect = defaultHibernateDialect;
    }

    public String getValue() {
        return value;
    }

    public String getDefaultDriverClassName() {
        return defaultDriverClassName;
    }

    public String getDefaultHibernateDialect() {
        return defaultHibernateDialect;
    }

    public static SqlDatabaseType fromPropertyValue(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if ("mysql".equals(normalized) || "mariadb".equals(normalized)) {
            return MYSQL;
        }
        if ("postgres".equals(normalized) || "postgresql".equals(normalized) || "psql".equals(normalized)) {
            return POSTGRES;
        }
        throw new IllegalArgumentException("Unsupported database.sql.type: " + value + ". Supported values: postgres, mysql");
    }

    public static SqlDatabaseType fromJdbcUrl(String jdbcUrl) {
        if (jdbcUrl != null) {
            String normalized = jdbcUrl.trim().toLowerCase(Locale.ROOT);
            if (normalized.startsWith("jdbc:mysql:") || normalized.startsWith("jdbc:mariadb:")) {
                return MYSQL;
            }
            if (normalized.startsWith("jdbc:postgresql:") || normalized.startsWith("jdbc:tc:postgresql:")) {
                return POSTGRES;
            }
            if (normalized.startsWith("jdbc:tc:mysql:")) {
                return MYSQL;
            }
        }
        return POSTGRES;
    }

}
