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
package org.thingsboard.server.dao;

import org.hibernate.boot.model.TypeContributions;
import org.hibernate.dialect.MySQL57Dialect;
import org.hibernate.dialect.function.SQLFunctionTemplate;
import org.hibernate.type.BooleanType;
import org.hibernate.type.UUIDCharType;
import org.hibernate.service.ServiceRegistry;

import java.util.UUID;

/**
 * Common ThingsBoard dialect for MySQL 5.7 and MySQL 8.x.
 *
 * The Hibernate 5 dialect intentionally uses the MySQL 5 compatible SQL
 * baseline so that generated statements remain executable by both versions.
 */
public class ThingsboardMySQLDialect extends MySQL57Dialect {

    public ThingsboardMySQLDialect() {
        super();
        registerFunction("ilike", new SQLFunctionTemplate(BooleanType.INSTANCE, "(lower(?1) like lower(?2))"));
    }

    @Override
    public void contributeTypes(TypeContributions typeContributions, ServiceRegistry serviceRegistry) {
        super.contributeTypes(typeContributions, serviceRegistry);
        // ThingsBoard stores every UUID in VARCHAR(36). Register the Java UUID
        // type globally so parameters in native queries are not sent as BINARY(16).
        typeContributions.contributeType(UUIDCharType.INSTANCE, "uuid-char", UUID.class.getName());
    }
}
