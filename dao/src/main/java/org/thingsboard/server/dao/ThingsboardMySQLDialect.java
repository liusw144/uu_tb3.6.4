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
import org.hibernate.exception.spi.TemplatedViolatedConstraintNameExtracter;
import org.hibernate.exception.spi.ViolatedConstraintNameExtracter;
import org.hibernate.internal.util.JdbcExceptionHelper;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.type.BooleanType;
import org.hibernate.type.StringType;
import org.hibernate.type.UUIDCharType;
import org.hibernate.type.descriptor.sql.SqlTypeDescriptor;
import org.thingsboard.server.dao.util.mapping.JsonBinarySqlTypeDescriptor;
import org.thingsboard.server.dao.util.mapping.JsonStringSqlTypeDescriptor;

import java.sql.SQLException;
import java.util.UUID;

/**
 * Unified ThingsBoard Hibernate 5.6 dialect for MySQL 5.7, 8.0, and 8.4.
 *
 * Transparently adapts upstream PostgreSQL entity mappings (UUID, pg-uuid, jsonb,
 * ilike, uuid) and constraint violation extraction without modifying entity classes.
 */
public class ThingsboardMySQLDialect extends MySQL57Dialect {

    private static final ViolatedConstraintNameExtracter MYSQL_CONSTRAINT_EXTRACTER =
            new TemplatedViolatedConstraintNameExtracter() {
                @Override
                protected String doExtractConstraintName(SQLException sqle) throws NumberFormatException {
                    int errorCode = JdbcExceptionHelper.extractErrorCode(sqle);
                    String message = sqle.getMessage();
                    if (message == null) {
                        return null;
                    }
                    // Duplicate entry '...' for key 'constraint_name' or 'table.constraint_name' (MySQL 8.0.19+/8.4)
                    if (errorCode == 1062) {
                        String rawKey = extractUsingTemplate("for key '", "'", message);
                        if (rawKey == null) {
                            rawKey = extractUsingTemplate("for key \"", "\"", message);
                        }
                        if (rawKey != null) {
                            int dotIndex = rawKey.lastIndexOf('.');
                            if (dotIndex >= 0 && dotIndex + 1 < rawKey.length()) {
                                return rawKey.substring(dotIndex + 1);
                            }
                            return rawKey;
                        }
                    }
                    // Foreign key constraint violation: Cannot delete/update parent (1451) or add/update child (1452)
                    if (errorCode == 1451 || errorCode == 1452) {
                        String fkName = extractUsingTemplate("CONSTRAINT `", "` FOREIGN KEY", message);
                        if (fkName == null) {
                            fkName = extractUsingTemplate("CONSTRAINT \"", "\" FOREIGN KEY", message);
                        }
                        if (fkName != null) {
                            return fkName;
                        }
                    }
                    return null;
                }
            };

    public ThingsboardMySQLDialect() {
        super();
        registerFunction("ilike", new SQLFunctionTemplate(BooleanType.INSTANCE, "(lower(?1) like lower(?2))"));
        registerFunction("uuid", new SQLFunctionTemplate(StringType.INSTANCE, "?1"));
    }

    @Override
    public void contributeTypes(TypeContributions typeContributions, ServiceRegistry serviceRegistry) {
        super.contributeTypes(typeContributions, serviceRegistry);
        // ThingsBoard stores UUIDs in VARCHAR(36) on MySQL. Register globally for
        // UUID, uuid-char, and upstream pg-uuid annotations.
        typeContributions.contributeType(UUIDCharType.INSTANCE, "pg-uuid", "uuid-char", UUID.class.getName());
    }

    @Override
    public SqlTypeDescriptor remapSqlTypeDescriptor(SqlTypeDescriptor sqlTypeDescriptor) {
        if (sqlTypeDescriptor instanceof JsonBinarySqlTypeDescriptor) {
            return JsonStringSqlTypeDescriptor.INSTANCE;
        }
        return super.remapSqlTypeDescriptor(sqlTypeDescriptor);
    }

    @Override
    public ViolatedConstraintNameExtracter getViolatedConstraintNameExtracter() {
        return MYSQL_CONSTRAINT_EXTRACTER;
    }

}
