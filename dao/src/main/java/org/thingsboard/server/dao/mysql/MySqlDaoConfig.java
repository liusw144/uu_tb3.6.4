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
package org.thingsboard.server.dao.mysql;

import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.thingsboard.server.dao.ThingsboardMySQLDialect;
import org.thingsboard.server.dao.ThingsboardPostgreSQLDialect;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.TbAutoConfiguration;

@Configuration
@TbAutoConfiguration
@MySqlDao
@ComponentScan(basePackages = {
        "org.thingsboard.server.dao.mysql.alarm",
        "org.thingsboard.server.dao.mysql.attributes",
        "org.thingsboard.server.dao.mysql.device",
        "org.thingsboard.server.dao.mysql.edge",
        "org.thingsboard.server.dao.mysql.event",
        "org.thingsboard.server.dao.mysql.insert",
        "org.thingsboard.server.dao.mysql.notification",
        "org.thingsboard.server.dao.mysql.ota",
        "org.thingsboard.server.dao.mysql.query",
        "org.thingsboard.server.dao.mysql.resource",
        "org.thingsboard.server.dao.mysql.rule",
        "org.thingsboard.server.dao.mysql.user",
        "org.thingsboard.server.dao.mysql.widget"
})
@EnableJpaRepositories(basePackages = {
        "org.thingsboard.server.dao.mysql.attributes",
        "org.thingsboard.server.dao.mysql.device",
        "org.thingsboard.server.dao.mysql.event",
        "org.thingsboard.server.dao.mysql.notification",
        "org.thingsboard.server.dao.mysql.ota",
        "org.thingsboard.server.dao.mysql.resource",
        "org.thingsboard.server.dao.mysql.rule",
        "org.thingsboard.server.dao.mysql.user",
        "org.thingsboard.server.dao.mysql.widget"
})
@EnableTransactionManagement
public class MySqlDaoConfig {

    @Bean
    public HibernatePropertiesCustomizer mySqlHibernateDialectCustomizer() {
        return hibernateProperties -> {
            Object current = hibernateProperties.get("hibernate.dialect");
            if (current == null
                    || current.toString().trim().isEmpty()
                    || ThingsboardPostgreSQLDialect.class.getName().equals(current.toString().trim())) {
                hibernateProperties.put("hibernate.dialect", ThingsboardMySQLDialect.class.getName());
            }
        };
    }

}
