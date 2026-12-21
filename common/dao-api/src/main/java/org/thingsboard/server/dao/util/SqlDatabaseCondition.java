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

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Spring {@link Condition} implementations that detect the active SQL backend
 * from {@code database.sql.type} / {@code DATABASE_SQL_TYPE} or {@code spring.datasource.url} /
 * {@code SPRING_DATASOURCE_URL}. Works identically in both Spring Boot and plain Spring Framework
 * test contexts (e.g. {@code AnnotationConfigContextLoader}).
 */
public final class SqlDatabaseCondition {

    private static final String DETECTED_TYPE_PLACEHOLDER = "thingsboard.sql.detected-type";
    private static final String DEFAULTS_SOURCE_NAME = "thingsboardSqlDatabaseDefaults";

    private SqlDatabaseCondition() {
    }

    public static SqlDatabaseType detect(Environment environment) {
        if (environment == null) {
            return SqlDatabaseType.POSTGRES;
        }
        String explicitType = resolveExplicitProperty(environment, "database.sql.type", "DATABASE_SQL_TYPE");
        if (explicitType != null) {
            return SqlDatabaseType.fromPropertyValue(explicitType);
        }
        String jdbcUrl = resolveExplicitProperty(environment, "spring.datasource.url", "SPRING_DATASOURCE_URL");
        return SqlDatabaseType.fromJdbcUrl(jdbcUrl);
    }

    private static String resolveExplicitProperty(Environment environment, String propertyKey, String envKey) {
        if (environment instanceof ConfigurableEnvironment) {
            ConfigurableEnvironment configurable = (ConfigurableEnvironment) environment;
            for (PropertySource<?> source : configurable.getPropertySources()) {
                if (DEFAULTS_SOURCE_NAME.equals(source.getName())) {
                    continue;
                }
                Object raw = source.getProperty(propertyKey);
                if (raw == null && envKey != null) {
                    raw = source.getProperty(envKey);
                }
                if (raw != null) {
                    String rawStr = raw.toString().trim();
                    if (rawStr.isEmpty() || rawStr.contains(DETECTED_TYPE_PLACEHOLDER)) {
                        continue;
                    }
                    String resolved = resolveValue(environment, rawStr);
                    if (resolved != null) {
                        return resolved;
                    }
                }
            }
            return null;
        }
        String value = resolveValue(environment, environment.getProperty(propertyKey));
        if (value == null && envKey != null) {
            value = resolveValue(environment, environment.getProperty(envKey));
        }
        return value;
    }

    private static String resolveValue(Environment environment, String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.contains(DETECTED_TYPE_PLACEHOLDER)) {
            return null;
        }
        if (trimmed.contains("${")) {
            try {
                trimmed = environment.resolvePlaceholders(trimmed).trim();
            } catch (IllegalArgumentException ignored) {
                return null;
            }
            if (trimmed.isEmpty() || trimmed.contains("${")) {
                return null;
            }
        }
        return trimmed;
    }

    public static class PostgresCondition implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return detect(context.getEnvironment()) == SqlDatabaseType.POSTGRES;
        }
    }

    public static class MySqlCondition implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return detect(context.getEnvironment()) == SqlDatabaseType.MYSQL;
        }
    }

}
