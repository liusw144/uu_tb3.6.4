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
package org.thingsboard.server.dao.mysql.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.thingsboard.server.dao.util.SqlDatabaseCondition;
import org.thingsboard.server.dao.util.SqlDatabaseType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Automatically detects the active SQL database backend (PostgreSQL or MySQL)
 * from {@code database.sql.type} or {@code spring.datasource.url} before Spring
 * evaluates {@code @Conditional} annotations and JPA auto-configuration.
 */
public class SqlDatabaseEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    public static final String PROPERTY_SOURCE_NAME = "thingsboardSqlDatabaseDefaults";
    public static final String DATABASE_SQL_TYPE_PROPERTY = "database.sql.type";
    public static final String DETECTED_TYPE_PROPERTY = "thingsboard.sql.detected-type";
    public static final String DEFAULT_DRIVER_PROPERTY = "thingsboard.sql.default-driver-class-name";
    public static final String DEFAULT_DIALECT_PROPERTY = "thingsboard.sql.default-hibernate-dialect";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        SqlDatabaseType detectedType = SqlDatabaseCondition.detect(environment);

        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put(DETECTED_TYPE_PROPERTY, detectedType.getValue());
        defaults.put(DEFAULT_DRIVER_PROPERTY, detectedType.getDefaultDriverClassName());
        defaults.put(DEFAULT_DIALECT_PROPERTY, detectedType.getDefaultHibernateDialect());
        defaults.put(DATABASE_SQL_TYPE_PROPERTY, detectedType.getValue());
        defaults.put("spring.datasource.driver-class-name", detectedType.getDefaultDriverClassName());
        defaults.put("spring.datasource.driverClassName", detectedType.getDefaultDriverClassName());
        defaults.put("spring.jpa.properties.hibernate.dialect", detectedType.getDefaultHibernateDialect());

        if (environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            environment.getPropertySources().remove(PROPERTY_SOURCE_NAME);
        }
        environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, defaults));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 10;
    }

}
