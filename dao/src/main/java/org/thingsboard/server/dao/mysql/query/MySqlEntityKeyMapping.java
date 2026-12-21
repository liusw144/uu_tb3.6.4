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

import org.thingsboard.server.common.data.DataConstants;
import org.thingsboard.server.common.data.EntityType;
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.query.EntityCountQuery;
import org.thingsboard.server.common.data.query.EntityDataQuery;
import org.thingsboard.server.common.data.query.EntityFilter;
import org.thingsboard.server.common.data.query.EntityFilterType;
import org.thingsboard.server.common.data.query.EntityKeyType;
import org.thingsboard.server.dao.sql.query.EntityKeyMapping;
import org.thingsboard.server.dao.sql.query.QueryContext;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * MySQL 5.7 / 8.0 / 8.4 compatible key mapping for dynamic EntityDataQuery execution.
 * Fixes:
 * - Replaces PG LATERAL join for EntityKeyType.ATTRIBUTE with a per-entity grouped subquery join (works on 5.7/8.0/8.4).
 * - Uses CONCAT(...) instead of PG || and CAST(... AS CHAR) instead of CAST(... AS varchar).
 * - Formats bool_v as 'true'/'false' (not '1'/'0') and preserves NULL in numeric sort expressions.
 * - Uses (long_v + 0.0) instead of CAST(... AS DOUBLE) for MySQL 5.7 compatibility.
 */
public class MySqlEntityKeyMapping extends EntityKeyMapping {

    public static List<EntityKeyMapping> prepareMySqlKeyMapping(EntityDataQuery query) {
        return EntityKeyMapping.prepareKeyMapping(query).stream()
                .map(MySqlEntityKeyMapping::copyFrom)
                .collect(Collectors.toList());
    }

    public static List<EntityKeyMapping> prepareMySqlEntityCountKeyMapping(EntityCountQuery query) {
        return EntityKeyMapping.prepareEntityCountKeyMapping(query).stream()
                .map(MySqlEntityKeyMapping::copyFrom)
                .collect(Collectors.toList());
    }

    private static MySqlEntityKeyMapping copyFrom(EntityKeyMapping src) {
        MySqlEntityKeyMapping copy = new MySqlEntityKeyMapping();
        copy.setIndex(src.getIndex());
        copy.setAlias(src.getAlias());
        copy.setLatest(src.isLatest());
        copy.setSelection(src.isSelection());
        copy.setSearchable(src.isSearchable());
        copy.setSortOrder(src.isSortOrder());
        copy.setIgnore(src.isIgnore());
        copy.setKeyFilters(src.getKeyFilters());
        copy.setEntityKey(src.getEntityKey());
        copy.setParamIdx(src.getParamIdx());
        return copy;
    }

    @Override
    public String toSelection(EntityFilterType filterType, EntityType entityType) {
        if (getEntityKey().getType().equals(EntityKeyType.ENTITY_FIELD)) {
            String pgSel = super.toSelection(filterType, entityType);
            return pgSel.replace(" as varchar)", " as char)");
        } else if (getEntityKey().getType().equals(EntityKeyType.TIME_SERIES)) {
            return buildMySqlTimeSeriesOrAttrSelection(false);
        } else {
            return buildMySqlTimeSeriesOrAttrSelection(true);
        }
    }

    @Override
    public String toLatestJoin(QueryContext ctx, EntityFilter entityFilter, EntityType entityType) {
        String alias = getAlias();
        String keyIdParam = alias + "_key_id";
        boolean isRelationsQuery = entityFilter.getType().equals(EntityFilterType.RELATIONS_QUERY);
        String entityTypeStr = isRelationsQuery ? "entities.entity_type" : "'" + entityType.name() + "'";

        ctx.addStringParameter(keyIdParam, getEntityKey().getKey());
        String filterQuery = toQueries(ctx, entityFilter.getType())
                .filter(StringUtils::isNotEmpty)
                .collect(Collectors.joining(" AND "));
        boolean hasFilterWithValues = hasFilter() && hasFilterValuesForAlias(ctx, alias, keyIdParam);
        String filterClause = StringUtils.isNotEmpty(filterQuery) ? " AND (" + filterQuery + ")" : "";

        if (getEntityKey().getType().equals(EntityKeyType.TIME_SERIES)) {
            String join = hasFilterWithValues ? "INNER JOIN" : "LEFT JOIN";
            return String.format("%s ts_kv_latest %s ON %s.entity_id = entities.id AND %s.`key` = (SELECT key_id FROM ts_kv_dictionary WHERE `key` = :%s)%s",
                    join, alias, alias, alias, keyIdParam, filterClause);
        }

        if (!getEntityKey().getType().equals(EntityKeyType.ATTRIBUTE)) {
            String join = hasFilterWithValues ? "INNER JOIN" : "LEFT JOIN";
            String scope;
            if (getEntityKey().getType().equals(EntityKeyType.CLIENT_ATTRIBUTE)) {
                scope = DataConstants.CLIENT_SCOPE;
            } else if (getEntityKey().getType().equals(EntityKeyType.SHARED_ATTRIBUTE)) {
                scope = DataConstants.SHARED_SCOPE;
            } else {
                scope = DataConstants.SERVER_SCOPE;
            }
            return String.format("%s attribute_kv %s ON %s.entity_id = entities.id AND %s.entity_type = %s AND %s.attribute_key = :%s AND %s.attribute_type = '%s'%s",
                    join, alias, alias, alias, entityTypeStr, alias, keyIdParam, alias, scope, filterClause);
        }

        // EntityKeyType.ATTRIBUTE (any scope): select the latest scope per (entity_type, entity_id, attribute_key)
        // Compatible with MySQL 5.7.44, 8.0.46, and 8.4.8 under ONLY_FULL_GROUP_BY.
        String join = hasFilterWithValues ? "INNER JOIN" : "LEFT JOIN";
        String innerEntityTypeFilter = isRelationsQuery ? "" : " AND " + alias + ".entity_type = '" + entityType.name() + "'";
        String innerWhere = alias + ".attribute_key = :" + keyIdParam + innerEntityTypeFilter + filterClause;

        String groupedSubquery = String.format(
                "(SELECT ak_pick.* FROM attribute_kv ak_pick INNER JOIN (" +
                        "SELECT %s.entity_type, %s.entity_id, %s.attribute_key, " +
                        "SUBSTRING_INDEX(GROUP_CONCAT(%s.attribute_type ORDER BY %s.last_update_ts DESC, %s.attribute_type ASC), ',', 1) AS win_scope " +
                        "FROM attribute_kv %s WHERE %s " +
                        "GROUP BY %s.entity_type, %s.entity_id, %s.attribute_key" +
                        ") ak_win ON ak_pick.entity_type = ak_win.entity_type " +
                        "AND ak_pick.entity_id = ak_win.entity_id " +
                        "AND ak_pick.attribute_key = ak_win.attribute_key " +
                        "AND ak_pick.attribute_type = ak_win.win_scope) %s",
                alias, alias, alias,
                alias, alias, alias,
                alias, innerWhere,
                alias, alias, alias,
                alias);

        return String.format("%s %s ON %s.entity_id = entities.id AND %s.entity_type = %s",
                join, groupedSubquery, alias, alias, entityTypeStr);
    }

    private String buildMySqlTimeSeriesOrAttrSelection(boolean attr) {
        String alias = getAlias();
        String attrValAlias = getValueAlias();
        String attrTsAlias = getTsAlias();
        String boolAsStr = String.format(
                "CASE WHEN %s.bool_v IS NULL THEN '' WHEN %s.bool_v = 1 THEN 'true' ELSE 'false' END",
                alias, alias);
        String attrValSelection = String.format(
                "CONCAT(%s, COALESCE(%s.str_v, ''), COALESCE(CAST(%s.long_v AS CHAR), ''), " +
                        "COALESCE(CAST(%s.dbl_v AS CHAR), ''), COALESCE(CAST(%s.json_v AS CHAR), '')) AS %s",
                boolAsStr, alias, alias, alias, alias, attrValAlias);
        String attrTsSelection = String.format("%s.%s AS %s", alias, attr ? "last_update_ts" : "ts", attrTsAlias);
        if (isSortOrder()) {
            String attrNumAlias = getSortOrderNumAlias();
            String attrVarcharAlias = getSortOrderStrAlias();
            String attrSortOrderSelection = String.format(
                    "COALESCE(%s.dbl_v, (%s.long_v + 0.0), (CASE WHEN %s.bool_v IS NULL THEN NULL WHEN %s.bool_v = 1 THEN 1 ELSE 0 END)) AS %s, " +
                            "COALESCE(%s.str_v, CAST(%s.json_v AS CHAR), '') AS %s",
                    alias, alias, alias, alias, attrNumAlias, alias, alias, attrVarcharAlias);
            return String.join(", ", attrValSelection, attrTsSelection, attrSortOrderSelection);
        }
        return String.join(", ", attrValSelection, attrTsSelection);
    }

    private static boolean hasFilterValuesForAlias(QueryContext ctx, String alias, String keyIdParam) {
        return Arrays.stream(ctx.getParameterNames())
                .anyMatch(p -> !p.equals(keyIdParam) && p.startsWith(alias));
    }

}
