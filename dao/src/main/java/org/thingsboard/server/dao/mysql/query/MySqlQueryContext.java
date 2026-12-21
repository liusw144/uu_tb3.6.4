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
package org.thingsboard.server.dao.mysql.query;

import org.thingsboard.server.dao.sql.query.QueryContext;
import org.thingsboard.server.dao.sql.query.QuerySecurityContext;

import java.sql.Types;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * MySQL-compatible QueryContext that binds UUID and List<UUID> parameters as VARCHAR(36) strings.
 */
public class MySqlQueryContext extends QueryContext {

    public MySqlQueryContext(QuerySecurityContext securityCtx) {
        super(securityCtx);
    }

    @Override
    public void addUuidParameter(String name, UUID value) {
        addParameter(name, value != null ? value.toString() : null, Types.VARCHAR, "VARCHAR");
    }

    @Override
    public void addUuidListParameter(String name, List<UUID> value) {
        List<String> strList = value == null ? Collections.emptyList()
                : value.stream().map(u -> u != null ? u.toString() : null).collect(Collectors.toList());
        addParameter(name, strList, Types.VARCHAR, "VARCHAR");
    }

}
