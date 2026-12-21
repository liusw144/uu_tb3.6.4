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

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import org.thingsboard.server.common.data.EntityType;
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.id.CustomerId;
import org.thingsboard.server.common.data.id.EntityId;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.query.ApiUsageStateFilter;
import org.thingsboard.server.common.data.query.AssetSearchQueryFilter;
import org.thingsboard.server.common.data.query.AssetTypeFilter;
import org.thingsboard.server.common.data.query.DeviceSearchQueryFilter;
import org.thingsboard.server.common.data.query.DeviceTypeFilter;
import org.thingsboard.server.common.data.query.EdgeSearchQueryFilter;
import org.thingsboard.server.common.data.query.EdgeTypeFilter;
import org.thingsboard.server.common.data.query.EntityCountQuery;
import org.thingsboard.server.common.data.query.EntityData;
import org.thingsboard.server.common.data.query.EntityDataPageLink;
import org.thingsboard.server.common.data.query.EntityDataQuery;
import org.thingsboard.server.common.data.query.EntityDataSortOrder;
import org.thingsboard.server.common.data.query.EntityFilter;
import org.thingsboard.server.common.data.query.EntityFilterType;
import org.thingsboard.server.common.data.query.EntityKeyType;
import org.thingsboard.server.common.data.query.EntityListFilter;
import org.thingsboard.server.common.data.query.EntityNameFilter;
import org.thingsboard.server.common.data.query.EntitySearchQueryFilter;
import org.thingsboard.server.common.data.query.EntityViewSearchQueryFilter;
import org.thingsboard.server.common.data.query.EntityViewTypeFilter;
import org.thingsboard.server.common.data.query.RelationsQueryFilter;
import org.thingsboard.server.common.data.query.SingleEntityFilter;
import org.thingsboard.server.common.data.relation.EntitySearchDirection;
import org.thingsboard.server.common.data.relation.RelationEntityTypeFilter;
import org.thingsboard.server.dao.sql.query.DefaultEntityQueryRepository;
import org.thingsboard.server.dao.sql.query.DefaultQueryLogComponent;
import org.thingsboard.server.dao.sql.query.EntityDataAdapter;
import org.thingsboard.server.dao.sql.query.EntityKeyMapping;
import org.thingsboard.server.dao.sql.query.EntityQueryRepository;
import org.thingsboard.server.dao.sql.query.QueryContext;
import org.thingsboard.server.dao.sql.query.QuerySecurityContext;
import org.thingsboard.server.dao.util.MySqlDao;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * MySQL 5.7 / 8.0 / 8.4 implementation of EntityQueryRepository.
 * Uses cycle-safe Java BFS over the relation table for hierarchical relation queries
 * (avoiding recursive CTE incompatibility in 5.7 and 50-level UNION ALL explosion),
 * lowercase table names (Linux lower_case_table_names=0 safe), COALESCE-safe CONCAT,
 * and MySqlEntityKeyMapping.
 */
@Repository
@MySqlDao
@Slf4j
public class MySqlEntityQueryRepository implements EntityQueryRepository {

    private static final int RELATION_BATCH_SIZE = 500;

    private static final Map<EntityType, String> entityTableMap = new HashMap<>();
    private static final Map<EntityType, String> entityNameColumns = new HashMap<>();

    private static final String SELECT_PHONE = " CASE WHEN entity.entity_type = 'TENANT' THEN (SELECT phone FROM tenant WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN (SELECT phone FROM customer WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT phone FROM tb_user WHERE id = entity.entity_id) END AS phone";
    private static final String SELECT_ZIP = " CASE WHEN entity.entity_type = 'TENANT' THEN (SELECT zip FROM tenant WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN (SELECT zip FROM customer WHERE id = entity.entity_id) END AS zip";
    private static final String SELECT_ADDRESS_2 = " CASE WHEN entity.entity_type = 'TENANT'" +
            " THEN (SELECT address2 FROM tenant WHERE id = entity.entity_id) WHEN entity.entity_type = 'CUSTOMER' " +
            " THEN (SELECT address2 FROM customer WHERE id = entity.entity_id) END AS address2";
    private static final String SELECT_ADDRESS = " CASE WHEN entity.entity_type = 'TENANT'" +
            " THEN (SELECT address FROM tenant WHERE id = entity.entity_id) WHEN entity.entity_type = 'CUSTOMER' " +
            " THEN (SELECT address FROM customer WHERE id = entity.entity_id) END AS address";
    private static final String SELECT_CITY = " CASE WHEN entity.entity_type = 'TENANT'" +
            " THEN (SELECT city FROM tenant WHERE id = entity.entity_id) WHEN entity.entity_type = 'CUSTOMER' " +
            " THEN (SELECT city FROM customer WHERE id = entity.entity_id) END AS city";
    private static final String SELECT_STATE = " CASE WHEN entity.entity_type = 'TENANT'" +
            " THEN (SELECT state FROM tenant WHERE id = entity.entity_id) WHEN entity.entity_type = 'CUSTOMER' " +
            " THEN (SELECT state FROM customer WHERE id = entity.entity_id) END AS state";
    private static final String SELECT_COUNTRY = " CASE WHEN entity.entity_type = 'TENANT'" +
            " THEN (SELECT country FROM tenant WHERE id = entity.entity_id) WHEN entity.entity_type = 'CUSTOMER' " +
            " THEN (SELECT country FROM customer WHERE id = entity.entity_id) END AS country";
    private static final String SELECT_TITLE = " CASE WHEN entity.entity_type = 'TENANT'" +
            " THEN (SELECT title FROM tenant WHERE id = entity.entity_id) WHEN entity.entity_type = 'CUSTOMER' " +
            " THEN (SELECT title FROM customer WHERE id = entity.entity_id) END AS title";
    private static final String SELECT_LAST_NAME = " CASE WHEN entity.entity_type = 'USER'" +
            " THEN (SELECT last_name FROM tb_user WHERE id = entity.entity_id) END AS last_name";
    private static final String SELECT_FIRST_NAME = " CASE WHEN entity.entity_type = 'USER'" +
            " THEN (SELECT first_name FROM tb_user WHERE id = entity.entity_id) END AS first_name";
    private static final String SELECT_REGION = " CASE WHEN entity.entity_type = 'TENANT'" +
            " THEN (SELECT region FROM tenant WHERE id = entity.entity_id) END AS region";
    private static final String SELECT_EMAIL = " CASE" +
            " WHEN entity.entity_type = 'TENANT' THEN (SELECT email FROM tenant WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN (SELECT email FROM customer WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT email FROM tb_user WHERE id = entity.entity_id)" +
            " END AS email";
    private static final String SELECT_CUSTOMER_ID = " CASE" +
            " WHEN entity.entity_type = 'TENANT' THEN '" + TenantId.NULL_UUID + "'" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN entity.entity_id" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT customer_id FROM tb_user WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DASHBOARD' THEN NULL" +
            " WHEN entity.entity_type = 'ASSET' THEN (SELECT customer_id FROM asset WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DEVICE' THEN (SELECT customer_id FROM device WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ENTITY_VIEW' THEN (SELECT customer_id FROM entity_view WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'EDGE' THEN (SELECT customer_id FROM edge WHERE id = entity.entity_id)" +
            " END AS customer_id";
    private static final String SELECT_TENANT_ID = "SELECT CASE" +
            " WHEN entity.entity_type = 'TENANT' THEN entity.entity_id" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN (SELECT tenant_id FROM customer WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT tenant_id FROM tb_user WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DASHBOARD' THEN (SELECT tenant_id FROM dashboard WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ASSET' THEN (SELECT tenant_id FROM asset WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DEVICE' THEN (SELECT tenant_id FROM device WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ENTITY_VIEW' THEN (SELECT tenant_id FROM entity_view WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'EDGE' THEN (SELECT tenant_id FROM edge WHERE id = entity.entity_id)" +
            " END AS tenant_id";
    private static final String SELECT_CREATED_TIME = " CASE" +
            " WHEN entity.entity_type = 'TENANT' THEN (SELECT created_time FROM tenant WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN (SELECT created_time FROM customer WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT created_time FROM tb_user WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DASHBOARD' THEN (SELECT created_time FROM dashboard WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ASSET' THEN (SELECT created_time FROM asset WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DEVICE' THEN (SELECT created_time FROM device WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ENTITY_VIEW' THEN (SELECT created_time FROM entity_view WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'EDGE' THEN (SELECT created_time FROM edge WHERE id = entity.entity_id)" +
            " END AS created_time";
    private static final String SELECT_NAME = " CASE" +
            " WHEN entity.entity_type = 'TENANT' THEN (SELECT title FROM tenant WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN (SELECT title FROM customer WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT CONCAT(COALESCE(first_name, ''), ' ', COALESCE(last_name, '')) FROM tb_user WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DASHBOARD' THEN (SELECT title FROM dashboard WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ASSET' THEN (SELECT name FROM asset WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DEVICE' THEN (SELECT name FROM device WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ENTITY_VIEW' THEN (SELECT name FROM entity_view WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'EDGE' THEN (SELECT name FROM edge WHERE id = entity.entity_id)" +
            " END AS name";
    private static final String SELECT_TYPE = " CASE" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT authority FROM tb_user WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ASSET' THEN (SELECT type FROM asset WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DEVICE' THEN (SELECT type FROM device WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ENTITY_VIEW' THEN (SELECT type FROM entity_view WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'EDGE' THEN (SELECT type FROM edge WHERE id = entity.entity_id)" +
            " ELSE entity.entity_type END AS type";
    private static final String SELECT_LABEL = " CASE" +
            " WHEN entity.entity_type = 'TENANT' THEN (SELECT title FROM tenant WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN (SELECT title FROM customer WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT CONCAT(COALESCE(first_name, ''), ' ', COALESCE(last_name, '')) FROM tb_user WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DASHBOARD' THEN (SELECT title FROM dashboard WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ASSET' THEN (SELECT label FROM asset WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DEVICE' THEN (SELECT label FROM device WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ENTITY_VIEW' THEN (SELECT name FROM entity_view WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'EDGE' THEN (SELECT label FROM edge WHERE id = entity.entity_id)" +
            " END AS label";
    private static final String SELECT_ADDITIONAL_INFO = " CASE" +
            " WHEN entity.entity_type = 'TENANT' THEN (SELECT additional_info FROM tenant WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'CUSTOMER' THEN (SELECT additional_info FROM customer WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'USER' THEN (SELECT additional_info FROM tb_user WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DASHBOARD' THEN ''" +
            " WHEN entity.entity_type = 'ASSET' THEN (SELECT additional_info FROM asset WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'DEVICE' THEN (SELECT additional_info FROM device WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'ENTITY_VIEW' THEN (SELECT additional_info FROM entity_view WHERE id = entity.entity_id)" +
            " WHEN entity.entity_type = 'EDGE' THEN (SELECT additional_info FROM edge WHERE id = entity.entity_id)" +
            " END AS additional_info";
    private static final String SELECT_RELATED_PARENT_ID = "entity.parent_id AS parent_id";

    private static final String SELECT_API_USAGE_STATE = "(SELECT aus.id, aus.created_time, aus.tenant_id, aus.entity_id, " +
            "COALESCE((SELECT title FROM tenant WHERE id = aus.entity_id), (SELECT title FROM customer WHERE id = aus.entity_id)) AS name " +
            "FROM api_usage_state AS aus)";

    private static final Set<String> DEFAULT_RELATION_ENTITY_TYPES = Arrays.stream(DefaultEntityQueryRepository.RELATION_QUERY_ENTITY_TYPES)
            .map(EntityType::name)
            .collect(Collectors.toSet());

    static {
        entityTableMap.put(EntityType.ASSET, "asset");
        entityTableMap.put(EntityType.DEVICE, "device");
        entityTableMap.put(EntityType.ENTITY_VIEW, "entity_view");
        entityTableMap.put(EntityType.DASHBOARD, "dashboard");
        entityTableMap.put(EntityType.CUSTOMER, "customer");
        entityTableMap.put(EntityType.USER, "tb_user");
        entityTableMap.put(EntityType.TENANT, "tenant");
        entityTableMap.put(EntityType.API_USAGE_STATE, SELECT_API_USAGE_STATE);
        entityTableMap.put(EntityType.EDGE, "edge");
        entityTableMap.put(EntityType.RULE_CHAIN, "rule_chain");
        entityTableMap.put(EntityType.DEVICE_PROFILE, "device_profile");
        entityTableMap.put(EntityType.ASSET_PROFILE, "asset_profile");
        entityTableMap.put(EntityType.TENANT_PROFILE, "tenant_profile");

        entityNameColumns.put(EntityType.DEVICE, "name");
        entityNameColumns.put(EntityType.CUSTOMER, "title");
        entityNameColumns.put(EntityType.DASHBOARD, "title");
        entityNameColumns.put(EntityType.RULE_CHAIN, "name");
        entityNameColumns.put(EntityType.RULE_NODE, "name");
        entityNameColumns.put(EntityType.OTA_PACKAGE, "title");
        entityNameColumns.put(EntityType.ASSET_PROFILE, "name");
        entityNameColumns.put(EntityType.ASSET, "name");
        entityNameColumns.put(EntityType.DEVICE_PROFILE, "name");
        entityNameColumns.put(EntityType.USER, "email");
        entityNameColumns.put(EntityType.TENANT_PROFILE, "name");
        entityNameColumns.put(EntityType.TENANT, "title");
        entityNameColumns.put(EntityType.WIDGETS_BUNDLE, "title");
        entityNameColumns.put(EntityType.ENTITY_VIEW, "name");
        entityNameColumns.put(EntityType.TB_RESOURCE, "search_text");
        entityNameColumns.put(EntityType.EDGE, "name");
        entityNameColumns.put(EntityType.QUEUE, "name");
    }

    @Getter
    @Value("${sql.relations.max_level:50}")
    int maxLevelAllowed;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final DefaultQueryLogComponent queryLog;

    public MySqlEntityQueryRepository(NamedParameterJdbcTemplate jdbcTemplate,
                                      TransactionTemplate transactionTemplate,
                                      DefaultQueryLogComponent queryLog) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.queryLog = queryLog;
    }

    @Override
    public long countEntitiesByQuery(TenantId tenantId, CustomerId customerId, EntityCountQuery query) {
        EntityType entityType = DefaultEntityQueryRepository.resolveEntityType(query.getEntityFilter());
        MySqlQueryContext ctx = new MySqlQueryContext(new QuerySecurityContext(tenantId, customerId, entityType, TenantId.SYS_TENANT_ID.equals(tenantId)));
        if (query.getKeyFilters() == null || query.getKeyFilters().isEmpty()) {
            return transactionTemplate.execute(status -> {
                String entityTable = addEntityTableQuery(ctx, query.getEntityFilter());
                if (entityTable == null) {
                    return 0L;
                }
                ctx.append("SELECT COUNT(e.id) FROM ");
                ctx.append(entityTable);
                ctx.append(" e WHERE ");
                ctx.append(buildEntityWhere(ctx, query.getEntityFilter(), Collections.emptyList()));
                long startTs = System.currentTimeMillis();
                try {
                    Long cnt = jdbcTemplate.queryForObject(ctx.getQuery(), ctx, Long.class);
                    return cnt != null ? cnt : 0L;
                } finally {
                    queryLog.logQuery(ctx, ctx.getQuery(), System.currentTimeMillis() - startTs);
                }
            });
        } else {
            return transactionTemplate.execute(status -> {
                String entityTable = addEntityTableQuery(ctx, query.getEntityFilter());
                if (entityTable == null) {
                    return 0L;
                }
                List<EntityKeyMapping> mappings = MySqlEntityKeyMapping.prepareMySqlEntityCountKeyMapping(query);
                List<EntityKeyMapping> selectionMapping = mappings.stream().filter(EntityKeyMapping::isSelection).collect(Collectors.toList());
                List<EntityKeyMapping> entityFieldsSelectionMapping = selectionMapping.stream().filter(m -> !m.isLatest()).collect(Collectors.toList());
                List<EntityKeyMapping> entityFieldsFiltersMapping = mappings.stream().filter(m -> m.hasFilter() && !m.isLatest()).collect(Collectors.toList());
                List<EntityKeyMapping> allLatestMappings = mappings.stream().filter(EntityKeyMapping::isLatest).collect(Collectors.toList());

                String entityWhereClause = buildEntityWhere(ctx, query.getEntityFilter(), entityFieldsFiltersMapping);
                String latestJoinsCnt = EntityKeyMapping.buildLatestJoins(ctx, query.getEntityFilter(), entityType, allLatestMappings, true);
                String entityFieldsSelection = EntityKeyMapping.buildSelections(entityFieldsSelectionMapping, query.getEntityFilter().getType(), entityType);
                String entityTypeStr = query.getEntityFilter().getType().equals(EntityFilterType.RELATIONS_QUERY)
                        ? "e.entity_type" : "'" + entityType.name() + "'";
                if (!StringUtils.isEmpty(entityFieldsSelection)) {
                    entityFieldsSelection = String.format("e.id id, %s entity_type, %s", entityTypeStr, entityFieldsSelection);
                } else {
                    entityFieldsSelection = String.format("e.id id, %s entity_type", entityTypeStr);
                }

                String countQuery = String.format("SELECT COUNT(id) FROM (SELECT entities.* FROM (SELECT %s FROM %s e WHERE %s) entities %s) result",
                        entityFieldsSelection, entityTable, entityWhereClause, latestJoinsCnt);
                long startTs = System.currentTimeMillis();
                try {
                    Long cnt = jdbcTemplate.queryForObject(countQuery, ctx, Long.class);
                    return cnt != null ? cnt : 0L;
                } finally {
                    queryLog.logQuery(ctx, countQuery, System.currentTimeMillis() - startTs);
                }
            });
        }
    }

    @Override
    public PageData<EntityData> findEntityDataByQueryInternal(EntityDataQuery query) {
        return findEntityDataByQuery(null, null, query, true);
    }

    @Override
    public PageData<EntityData> findEntityDataByQuery(TenantId tenantId, CustomerId customerId, EntityDataQuery query) {
        return findEntityDataByQuery(tenantId, customerId, query, false);
    }

    public PageData<EntityData> findEntityDataByQuery(TenantId tenantId, CustomerId customerId, EntityDataQuery query, boolean ignorePermissionCheck) {
        return transactionTemplate.execute(status -> {
            EntityType entityType = DefaultEntityQueryRepository.resolveEntityType(query.getEntityFilter());
            MySqlQueryContext ctx = new MySqlQueryContext(new QuerySecurityContext(tenantId, customerId, entityType, ignorePermissionCheck));
            EntityDataPageLink pageLink = query.getPageLink();

            String entityTable = addEntityTableQuery(ctx, query.getEntityFilter());
            if (entityTable == null) {
                return new PageData<>();
            }

            List<EntityKeyMapping> mappings = MySqlEntityKeyMapping.prepareMySqlKeyMapping(query);
            List<EntityKeyMapping> selectionMapping = mappings.stream().filter(EntityKeyMapping::isSelection).collect(Collectors.toList());
            List<EntityKeyMapping> entityFieldsSelectionMapping = selectionMapping.stream().filter(m -> !m.isLatest()).collect(Collectors.toList());
            List<EntityKeyMapping> latestSelectionMapping = selectionMapping.stream().filter(EntityKeyMapping::isLatest).collect(Collectors.toList());
            List<EntityKeyMapping> entityFieldsFiltersMapping = mappings.stream().filter(m -> m.hasFilter() && !m.isLatest()).collect(Collectors.toList());
            List<EntityKeyMapping> allLatestMappings = mappings.stream().filter(EntityKeyMapping::isLatest).collect(Collectors.toList());

            String entityWhereClause = buildEntityWhere(ctx, query.getEntityFilter(), entityFieldsFiltersMapping);
            String latestJoinsCnt = EntityKeyMapping.buildLatestJoins(ctx, query.getEntityFilter(), entityType, allLatestMappings, true);
            String latestJoinsData = EntityKeyMapping.buildLatestJoins(ctx, query.getEntityFilter(), entityType, allLatestMappings, false);
            String textSearchQuery = buildTextSearchQuery(ctx, selectionMapping, pageLink.getTextSearch());
            String entityFieldsSelection = EntityKeyMapping.buildSelections(entityFieldsSelectionMapping, query.getEntityFilter().getType(), entityType);
            String entityTypeStr = query.getEntityFilter().getType().equals(EntityFilterType.RELATIONS_QUERY)
                    ? "e.entity_type" : "'" + entityType.name() + "'";
            if (!StringUtils.isEmpty(entityFieldsSelection)) {
                entityFieldsSelection = String.format("e.id id, %s entity_type, %s", entityTypeStr, entityFieldsSelection);
            } else {
                entityFieldsSelection = String.format("e.id id, %s entity_type", entityTypeStr);
            }
            String latestSelection = EntityKeyMapping.buildSelections(latestSelectionMapping, query.getEntityFilter().getType(), entityType);
            String topSelection = StringUtils.isEmpty(latestSelection) ? "entities.*" : "entities.*, " + latestSelection;

            String fromClauseCount = String.format("FROM (SELECT entities.* FROM (SELECT %s FROM %s e WHERE %s) entities %s) result %s",
                    entityFieldsSelection, entityTable, entityWhereClause, latestJoinsCnt, textSearchQuery);
            String fromClauseData = String.format("FROM (SELECT %s FROM (SELECT %s FROM %s e WHERE %s) entities %s) result %s",
                    topSelection, entityFieldsSelection, entityTable, entityWhereClause, latestJoinsData, textSearchQuery);

            if (!StringUtils.isEmpty(pageLink.getTextSearch())) {
                fromClauseCount = fromClauseData;
            }
            String countQuery = String.format("SELECT COUNT(id) %s", fromClauseCount);

            long startTs = System.currentTimeMillis();
            int totalElements;
            try {
                Integer cnt = jdbcTemplate.queryForObject(countQuery, ctx, Integer.class);
                totalElements = cnt != null ? cnt : 0;
            } finally {
                queryLog.logQuery(ctx, countQuery, System.currentTimeMillis() - startTs);
            }
            if (totalElements == 0) {
                return new PageData<>();
            }

            String dataQuery = String.format("SELECT * %s", fromClauseData);
            EntityDataSortOrder sortOrder = pageLink.getSortOrder();
            if (sortOrder != null) {
                Optional<EntityKeyMapping> sortOrderMappingOpt = mappings.stream().filter(EntityKeyMapping::isSortOrder).findFirst();
                if (sortOrderMappingOpt.isPresent()) {
                    EntityKeyMapping sortOrderMapping = sortOrderMappingOpt.get();
                    String direction = sortOrder.getDirection() == EntityDataSortOrder.Direction.ASC ? "ASC" : "DESC";
                    if (sortOrderMapping.getEntityKey().getType() == EntityKeyType.ENTITY_FIELD) {
                        dataQuery = String.format("%s ORDER BY %s %s, result.id %s",
                                dataQuery, sortOrderMapping.getValueAlias(), direction, direction);
                    } else {
                        String numAlias = sortOrderMapping.getSortOrderNumAlias();
                        String strAlias = sortOrderMapping.getSortOrderStrAlias();
                        // Match PostgreSQL NULL ordering: ASC NULLS LAST / DESC NULLS FIRST
                        String nullOrder = sortOrder.getDirection() == EntityDataSortOrder.Direction.ASC
                                ? String.format("(%s IS NULL) ASC", numAlias)
                                : String.format("(%s IS NOT NULL) ASC", numAlias);
                        dataQuery = String.format("%s ORDER BY %s, %s %s, %s %s, result.id %s",
                                dataQuery, nullOrder, numAlias, direction, strAlias, direction, direction);
                    }
                }
            }
            int startIndex = pageLink.getPageSize() * pageLink.getPage();
            if (pageLink.getPageSize() > 0) {
                dataQuery = String.format("%s LIMIT %s OFFSET %s", dataQuery, pageLink.getPageSize(), startIndex);
            }

            startTs = System.currentTimeMillis();
            List<Map<String, Object>> rows;
            try {
                rows = jdbcTemplate.queryForList(dataQuery, ctx);
            } finally {
                queryLog.logQuery(ctx, dataQuery, System.currentTimeMillis() - startTs);
            }
            return EntityDataAdapter.createEntityData(pageLink, selectionMapping, rows, totalElements);
        });
    }

    private String buildEntityWhere(QueryContext ctx, EntityFilter entityFilter, List<EntityKeyMapping> entityFieldsFilters) {
        String permissionQuery = buildPermissionQuery(ctx, entityFilter);
        String entityFilterQuery = buildEntityFilterQuery(ctx, entityFilter);
        String entityFieldsQuery = EntityKeyMapping.buildQuery(ctx, entityFieldsFilters, entityFilter.getType());
        String result = permissionQuery;
        if (!entityFilterQuery.isEmpty()) {
            result += " AND (" + entityFilterQuery + ")";
        }
        if (!entityFieldsQuery.isEmpty()) {
            result += " AND (" + entityFieldsQuery + ")";
        }
        return result;
    }

    private String buildPermissionQuery(QueryContext ctx, EntityFilter entityFilter) {
        if (ctx.isIgnorePermissionCheck()) {
            return "1=1";
        }
        switch (entityFilter.getType()) {
            case RELATIONS_QUERY:
            case DEVICE_SEARCH_QUERY:
            case ASSET_SEARCH_QUERY:
            case ENTITY_VIEW_SEARCH_QUERY:
            case EDGE_SEARCH_QUERY:
                return defaultPermissionQuery(ctx);
            case API_USAGE_STATE:
                CustomerId filterCustomerId = ((ApiUsageStateFilter) entityFilter).getCustomerId();
                if (ctx.getCustomerId() != null && !ctx.getCustomerId().isNullUid()) {
                    if (filterCustomerId != null && !filterCustomerId.equals(ctx.getCustomerId())) {
                        throw new SecurityException("Customer is not allowed to query other customer's data");
                    }
                    filterCustomerId = ctx.getCustomerId();
                }
                ctx.addUuidParameter("permissions_tenant_id", ctx.getTenantId().getId());
                if (filterCustomerId != null) {
                    ctx.addUuidParameter("permissions_customer_id", filterCustomerId.getId());
                    return "e.tenant_id = :permissions_tenant_id AND e.entity_id = :permissions_customer_id";
                } else {
                    return "e.tenant_id = :permissions_tenant_id AND e.entity_id = :permissions_tenant_id";
                }
            default:
                if (ctx.getEntityType() == EntityType.TENANT) {
                    ctx.addUuidParameter("permissions_tenant_id", ctx.getTenantId().getId());
                    return "e.id = :permissions_tenant_id";
                } else {
                    return defaultPermissionQuery(ctx);
                }
        }
    }

    private String defaultPermissionQuery(QueryContext ctx) {
        ctx.addUuidParameter("permissions_tenant_id", ctx.getTenantId().getId());
        if (ctx.getCustomerId() != null && !ctx.getCustomerId().isNullUid()) {
            ctx.addUuidParameter("permissions_customer_id", ctx.getCustomerId().getId());
            if (ctx.getEntityType() == EntityType.CUSTOMER) {
                return "e.tenant_id = :permissions_tenant_id AND e.id = :permissions_customer_id";
            } else if (ctx.getEntityType() == EntityType.API_USAGE_STATE) {
                return "e.tenant_id = :permissions_tenant_id AND e.entity_id = :permissions_customer_id";
            } else {
                return "e.tenant_id = :permissions_tenant_id AND e.customer_id = :permissions_customer_id";
            }
        } else {
            return "e.tenant_id = :permissions_tenant_id";
        }
    }

    private String buildEntityFilterQuery(QueryContext ctx, EntityFilter entityFilter) {
        switch (entityFilter.getType()) {
            case SINGLE_ENTITY:
                ctx.addUuidParameter("entity_filter_single_entity_id", ((SingleEntityFilter) entityFilter).getSingleEntity().getId());
                return "e.id = :entity_filter_single_entity_id";
            case ENTITY_LIST:
                List<String> entityList = ((EntityListFilter) entityFilter).getEntityList();
                if (entityList == null || entityList.isEmpty()) {
                    return "1 = 0";
                }
                ctx.addUuidListParameter("entity_filter_entity_ids", entityList.stream().map(UUID::fromString).collect(Collectors.toList()));
                return "e.id IN (:entity_filter_entity_ids)";
            case ENTITY_NAME:
                EntityNameFilter nameFilter = (EntityNameFilter) entityFilter;
                ctx.addStringParameter("entity_filter_name_filter", nameFilter.getEntityNameFilter());
                String nameCol = getNameColumn(nameFilter.getEntityType());
                if (nameFilter.getEntityNameFilter().startsWith("%") || nameFilter.getEntityNameFilter().endsWith("%")) {
                    return String.format("LOWER(e.%s) LIKE LOWER(:entity_filter_name_filter)", nameCol);
                }
                return String.format("LOWER(e.%s) LIKE LOWER(CONCAT(:entity_filter_name_filter, '%%'))", nameCol);
            case ASSET_TYPE:
            case DEVICE_TYPE:
            case ENTITY_VIEW_TYPE:
            case EDGE_TYPE:
                return typeQuery(ctx, entityFilter);
            case RELATIONS_QUERY:
            case DEVICE_SEARCH_QUERY:
            case ASSET_SEARCH_QUERY:
            case ENTITY_VIEW_SEARCH_QUERY:
            case EDGE_SEARCH_QUERY:
            case API_USAGE_STATE:
            case ENTITY_TYPE:
                return "";
            default:
                throw new RuntimeException("Not implemented!");
        }
    }

    /**
     * Returns the SQL table or subquery expression, or {@code null} if BFS relation resolution found zero matching entities.
     */
    private String addEntityTableQuery(QueryContext ctx, EntityFilter entityFilter) {
        switch (entityFilter.getType()) {
            case RELATIONS_QUERY:
                return relationQuery(ctx, (RelationsQueryFilter) entityFilter);
            case DEVICE_SEARCH_QUERY:
                DeviceSearchQueryFilter dq = (DeviceSearchQueryFilter) entityFilter;
                return entitySearchQuery(ctx, dq, EntityType.DEVICE, dq.getDeviceTypes());
            case ASSET_SEARCH_QUERY:
                AssetSearchQueryFilter aq = (AssetSearchQueryFilter) entityFilter;
                return entitySearchQuery(ctx, aq, EntityType.ASSET, aq.getAssetTypes());
            case ENTITY_VIEW_SEARCH_QUERY:
                EntityViewSearchQueryFilter evq = (EntityViewSearchQueryFilter) entityFilter;
                return entitySearchQuery(ctx, evq, EntityType.ENTITY_VIEW, evq.getEntityViewTypes());
            case EDGE_SEARCH_QUERY:
                EdgeSearchQueryFilter eq = (EdgeSearchQueryFilter) entityFilter;
                return entitySearchQuery(ctx, eq, EntityType.EDGE, eq.getEdgeTypes());
            default:
                return entityTableMap.get(ctx.getEntityType());
        }
    }

    private String entitySearchQuery(QueryContext ctx, EntitySearchQueryFilter filter, EntityType targetType, List<String> subTypes) {
        EntityId rootId = filter.getRootEntity();
        List<RelationEntityTypeFilter> etfs = Collections.singletonList(
                new RelationEntityTypeFilter(filter.getRelationType(), Collections.singletonList(targetType)));
        List<ResolvedRelatedEntity> resolved = traverseRelationsBfs(
                Collections.singletonList(rootId.getId().toString()),
                rootId.getEntityType().name(),
                filter.getDirection(),
                getMaxLevel(filter.getMaxLevel()),
                filter.isFetchLastLevelOnly(),
                false,
                etfs);
        if (resolved.isEmpty()) {
            return null;
        }
        List<String> matchedIds = resolved.stream().map(r -> r.entityId).distinct().collect(Collectors.toList());
        ctx.addStringListParameter("mysql_rel_entity_ids", matchedIds);
        String tableName = entityTableMap.get(targetType);
        StringBuilder sb = new StringBuilder("(SELECT tenant_id, customer_id, id, created_time, type, name, additional_info");
        if (!targetType.equals(EntityType.ENTITY_VIEW)) {
            sb.append(", label");
        }
        sb.append(" FROM ").append(tableName).append(" WHERE id IN (:mysql_rel_entity_ids)");
        if (subTypes != null && !subTypes.isEmpty()) {
            ctx.addStringListParameter("relation_sub_types", subTypes);
            sb.append(" AND type IN (:relation_sub_types)");
        }
        sb.append(")");
        return sb.toString();
    }

    private String relationQuery(QueryContext ctx, RelationsQueryFilter filter) {
        List<String> rootIds;
        String rootType;
        if (filter.isMultiRoot()) {
            if (filter.getMultiRootEntityIds() == null || filter.getMultiRootEntityIds().isEmpty()) {
                return null;
            }
            rootIds = new ArrayList<>(filter.getMultiRootEntityIds());
            rootType = filter.getMultiRootEntitiesType().name();
        } else {
            rootIds = Collections.singletonList(filter.getRootEntity().getId().toString());
            rootType = filter.getRootEntity().getEntityType().name();
        }

        List<ResolvedRelatedEntity> resolved = traverseRelationsBfs(
                rootIds,
                rootType,
                filter.getDirection(),
                getMaxLevel(filter.getMaxLevel()),
                filter.isFetchLastLevelOnly(),
                filter.isMultiRoot(),
                filter.getFilters());
        if (resolved.isEmpty()) {
            return null;
        }

        StringBuilder unionSubquery = new StringBuilder();
        for (int i = 0; i < resolved.size(); i++) {
            ResolvedRelatedEntity item = resolved.get(i);
            if (i > 0) {
                unionSubquery.append(" UNION ALL ");
            }
            String idParam = "rel_eid_" + i;
            String typeParam = "rel_etype_" + i;
            ctx.addStringParameter(idParam, item.entityId);
            ctx.addStringParameter(typeParam, item.entityType);
            if (filter.isMultiRoot()) {
                String parentParam = "rel_pid_" + i;
                ctx.addStringParameter(parentParam, item.parentId);
                unionSubquery.append("SELECT :").append(idParam).append(" AS entity_id, :")
                        .append(typeParam).append(" AS entity_type, :")
                        .append(parentParam).append(" AS parent_id");
            } else {
                unionSubquery.append("SELECT :").append(idParam).append(" AS entity_id, :")
                        .append(typeParam).append(" AS entity_type");
            }
        }

        String selectFields = SELECT_TENANT_ID + ", " + SELECT_CUSTOMER_ID
                + ", " + SELECT_CREATED_TIME + ", entity.entity_id AS id, "
                + SELECT_TYPE + ", " + SELECT_NAME + ", " + SELECT_LABEL + ", "
                + SELECT_FIRST_NAME + ", " + SELECT_LAST_NAME + ", " + SELECT_EMAIL + ", " + SELECT_REGION + ", "
                + SELECT_TITLE + ", " + SELECT_COUNTRY + ", " + SELECT_STATE + ", " + SELECT_CITY + ", "
                + SELECT_ADDRESS + ", " + SELECT_ADDRESS_2 + ", " + SELECT_ZIP + ", " + SELECT_PHONE + ", "
                + SELECT_ADDITIONAL_INFO + (filter.isMultiRoot() ? (", " + SELECT_RELATED_PARENT_ID) : "")
                + ", entity.entity_type AS entity_type";

        return "(" + selectFields + " FROM (" + unionSubquery + ") entity)";
    }

    /**
     * Cycle-safe BFS over the relation table (relation_type_group = 'COMMON') that matches
     * upstream PostgreSQL WITH RECURSIVE semantics across MySQL 5.7, 8.0, and 8.4.
     */
    private List<ResolvedRelatedEntity> traverseRelationsBfs(List<String> rootIds,
                                                             String rootType,
                                                             EntitySearchDirection direction,
                                                             int maxLevel,
                                                             boolean fetchLastLevelOnly,
                                                             boolean isMultiRoot,
                                                             List<RelationEntityTypeFilter> filters) {
        boolean isFrom = direction == EntitySearchDirection.FROM;
        String inIdCol = isFrom ? "from_id" : "to_id";
        String inTypeCol = isFrom ? "from_type" : "to_type";
        String outIdCol = isFrom ? "to_id" : "from_id";
        String outTypeCol = isFrom ? "to_type" : "from_type";

        // Key: (entityId, entityType, parentId-or-empty) -> max level reached
        Map<ResolvedKey, Integer> matchedMaxLevel = new LinkedHashMap<>();
        // Track all discovered edges so fetchLastLevelOnly can check if a node has matching outgoing edges
        Set<NodeKey> nodesWithMatchingChild = new HashSet<>();

        // Frontier maps node -> set of ancestor entityIds (prevent cycles)
        Map<NodeKey, Set<String>> frontier = new LinkedHashMap<>();
        for (String rId : rootIds) {
            NodeKey rootNode = new NodeKey(rId, rootType);
            Set<String> path = new HashSet<>();
            path.add(rId);
            frontier.put(rootNode, path);
        }

        for (int lvl = 1; lvl <= maxLevel && !frontier.isEmpty(); lvl++) {
            Map<String, List<NodeKey>> byType = new LinkedHashMap<>();
            for (NodeKey nk : frontier.keySet()) {
                byType.computeIfAbsent(nk.type, k -> new ArrayList<>()).add(nk);
            }

            Map<NodeKey, Set<String>> nextFrontier = new LinkedHashMap<>();
            for (Map.Entry<String, List<NodeKey>> entry : byType.entrySet()) {
                String currentInType = entry.getKey();
                List<NodeKey> nodesOfType = entry.getValue();
                for (int offset = 0; offset < nodesOfType.size(); offset += RELATION_BATCH_SIZE) {
                    List<NodeKey> batch = nodesOfType.subList(offset, Math.min(offset + RELATION_BATCH_SIZE, nodesOfType.size()));
                    List<String> batchIds = batch.stream().map(n -> n.id).collect(Collectors.toList());

                    String sql = String.format(
                            "SELECT %s AS in_id, %s AS in_type, %s AS out_id, %s AS out_type, relation_type " +
                                    "FROM relation WHERE relation_type_group = 'COMMON' AND %s = :inType AND %s IN (:inIds)",
                            inIdCol, inTypeCol, outIdCol, outTypeCol, inTypeCol, inIdCol);
                    MapSqlParameterSource params = new MapSqlParameterSource()
                            .addValue("inType", currentInType)
                            .addValue("inIds", batchIds);

                    List<Map<String, Object>> edges = jdbcTemplate.queryForList(sql, params);
                    for (Map<String, Object> edge : edges) {
                        String inId = Objects.toString(edge.get("in_id"), null);
                        String inType = Objects.toString(edge.get("in_type"), null);
                        String outId = Objects.toString(edge.get("out_id"), null);
                        String outType = Objects.toString(edge.get("out_type"), null);
                        String relType = Objects.toString(edge.get("relation_type"), null);
                        if (inId == null || outId == null || outType == null) {
                            continue;
                        }
                        NodeKey parentNode = new NodeKey(inId, inType);
                        Set<String> parentPath = frontier.get(parentNode);
                        if (parentPath == null) {
                            continue;
                        }

                        boolean edgeMatchesFilter = matchesRelationFilters(relType, outType, filters);
                        if (edgeMatchesFilter) {
                            nodesWithMatchingChild.add(parentNode);
                            ResolvedKey rk = new ResolvedKey(outId, outType, isMultiRoot ? inId : "");
                            int currentLvl = lvl;
                            matchedMaxLevel.merge(rk, currentLvl, Math::max);
                        }

                        if (lvl < maxLevel && !parentPath.contains(outId)) {
                            NodeKey childNode = new NodeKey(outId, outType);
                            nextFrontier.computeIfAbsent(childNode, k -> {
                                Set<String> childPath = new HashSet<>(parentPath);
                                childPath.add(outId);
                                return childPath;
                            });
                        }
                    }
                }
            }
            frontier = nextFrontier;
        }

        if (matchedMaxLevel.isEmpty()) {
            return Collections.emptyList();
        }

        // If fetchLastLevelOnly is true and we stopped before maxLevel for some nodes, verify whether any matched node at lvl < maxLevel
        // has a matching outgoing relation in the DB.
        Set<NodeKey> nodesToCheckOutgoing = new HashSet<>();
        if (fetchLastLevelOnly) {
            for (Map.Entry<ResolvedKey, Integer> e : matchedMaxLevel.entrySet()) {
                if (e.getValue() < maxLevel) {
                    NodeKey nk = new NodeKey(e.getKey().entityId, e.getKey().entityType);
                    if (!nodesWithMatchingChild.contains(nk)) {
                        nodesToCheckOutgoing.add(nk);
                    }
                }
            }
            if (!nodesToCheckOutgoing.isEmpty()) {
                Map<String, List<String>> checkByType = new HashMap<>();
                for (NodeKey nk : nodesToCheckOutgoing) {
                    checkByType.computeIfAbsent(nk.type, k -> new ArrayList<>()).add(nk.id);
                }
                for (Map.Entry<String, List<String>> entry : checkByType.entrySet()) {
                    List<String> ids = entry.getValue();
                    for (int offset = 0; offset < ids.size(); offset += RELATION_BATCH_SIZE) {
                        List<String> batchIds = ids.subList(offset, Math.min(offset + RELATION_BATCH_SIZE, ids.size()));
                        String sql = String.format(
                                "SELECT %s AS in_id, %s AS out_type, relation_type FROM relation " +
                                        "WHERE relation_type_group = 'COMMON' AND %s = :inType AND %s IN (:inIds)",
                                inIdCol, outTypeCol, inTypeCol, inIdCol);
                        List<Map<String, Object>> edges = jdbcTemplate.queryForList(sql,
                                new MapSqlParameterSource().addValue("inType", entry.getKey()).addValue("inIds", batchIds));
                        for (Map<String, Object> edge : edges) {
                            String inId = Objects.toString(edge.get("in_id"), null);
                            String outType = Objects.toString(edge.get("out_type"), null);
                            String relType = Objects.toString(edge.get("relation_type"), null);
                            if (inId != null && outType != null && matchesRelationFilters(relType, outType, filters)) {
                                nodesWithMatchingChild.add(new NodeKey(inId, entry.getKey()));
                            }
                        }
                    }
                }
            }
        }

        List<ResolvedRelatedEntity> results = new ArrayList<>();
        for (Map.Entry<ResolvedKey, Integer> e : matchedMaxLevel.entrySet()) {
            ResolvedKey rk = e.getKey();
            int reachedLvl = e.getValue();
            if (fetchLastLevelOnly && reachedLvl != maxLevel && nodesWithMatchingChild.contains(new NodeKey(rk.entityId, rk.entityType))) {
                continue;
            }
            results.add(new ResolvedRelatedEntity(rk.entityId, rk.entityType, isMultiRoot ? rk.parentId : null));
        }
        return results;
    }

    private boolean matchesRelationFilters(String relationType, String targetEntityType, List<RelationEntityTypeFilter> filters) {
        if (filters == null || filters.isEmpty()) {
            return DEFAULT_RELATION_ENTITY_TYPES.contains(targetEntityType);
        }
        boolean anyEffectiveFilter = false;
        for (RelationEntityTypeFilter etf : filters) {
            boolean hasRel = !StringUtils.isEmpty(etf.getRelationType());
            boolean hasTypes = etf.getEntityTypes() != null && !etf.getEntityTypes().isEmpty();
            if (!hasRel && !hasTypes) {
                continue;
            }
            anyEffectiveFilter = true;
            boolean relOk = !hasRel || etf.getRelationType().equals(relationType);
            boolean typeOk = !hasTypes || etf.getEntityTypes().stream().anyMatch(t -> t.name().equals(targetEntityType));
            if (relOk && typeOk) {
                return true;
            }
        }
        return !anyEffectiveFilter && DEFAULT_RELATION_ENTITY_TYPES.contains(targetEntityType);
    }

    private int getMaxLevel(int maxLevel) {
        return (maxLevel <= 0 || maxLevel > this.maxLevelAllowed) ? this.maxLevelAllowed : maxLevel;
    }

    private String buildTextSearchQuery(QueryContext ctx, List<EntityKeyMapping> selectionMapping, String searchText) {
        if (!StringUtils.isEmpty(searchText) && !selectionMapping.isEmpty()) {
            String sqlSearchText = "%" + searchText + "%";
            ctx.addStringParameter("lowerSearchTextParam", sqlSearchText);
            List<String> searchAliases = selectionMapping.stream()
                    .filter(EntityKeyMapping::isSearchable)
                    .map(EntityKeyMapping::getValueAlias)
                    .collect(Collectors.toList());
            if (searchAliases.isEmpty()) {
                return "";
            }
            String searchAliasesExpression;
            if (searchAliases.size() > 1) {
                searchAliasesExpression = "CONCAT(" + searchAliases.stream()
                        .map(a -> "COALESCE(" + a + ", '')")
                        .collect(Collectors.joining(", ")) + ")";
            } else {
                searchAliasesExpression = "COALESCE(" + searchAliases.get(0) + ", '')";
            }
            return String.format(" WHERE LOWER(%s) LIKE LOWER(:lowerSearchTextParam)", searchAliasesExpression);
        }
        return "";
    }

    private String typeQuery(QueryContext ctx, EntityFilter filter) {
        List<String> types;
        String name;
        String nameColumn;
        switch (filter.getType()) {
            case ASSET_TYPE:
                types = ((AssetTypeFilter) filter).getAssetTypes();
                name = ((AssetTypeFilter) filter).getAssetNameFilter();
                nameColumn = getNameColumn(EntityType.ASSET);
                break;
            case DEVICE_TYPE:
                types = ((DeviceTypeFilter) filter).getDeviceTypes();
                name = ((DeviceTypeFilter) filter).getDeviceNameFilter();
                nameColumn = getNameColumn(EntityType.DEVICE);
                break;
            case ENTITY_VIEW_TYPE:
                types = ((EntityViewTypeFilter) filter).getEntityViewTypes();
                name = ((EntityViewTypeFilter) filter).getEntityViewNameFilter();
                nameColumn = getNameColumn(EntityType.ENTITY_VIEW);
                break;
            case EDGE_TYPE:
                types = ((EdgeTypeFilter) filter).getEdgeTypes();
                name = ((EdgeTypeFilter) filter).getEdgeNameFilter();
                nameColumn = getNameColumn(EntityType.EDGE);
                break;
            default:
                throw new RuntimeException("Not supported!");
        }
        if (types == null || types.isEmpty()) {
            return "1 = 0";
        }
        String typesFilter = "e.type IN (:entity_filter_type_query_types)";
        ctx.addStringListParameter("entity_filter_type_query_types", types);
        if (!StringUtils.isEmpty(name)) {
            ctx.addStringParameter("entity_filter_type_query_name", name);
            if (name.startsWith("%") || name.endsWith("%")) {
                return typesFilter + " AND LOWER(e." + nameColumn + ") LIKE LOWER(:entity_filter_type_query_name)";
            }
            return typesFilter + " AND LOWER(e." + nameColumn + ") LIKE LOWER(CONCAT(:entity_filter_type_query_name, '%'))";
        }
        return typesFilter;
    }

    private String getNameColumn(EntityType entityType) {
        String nameColumn = entityNameColumns.get(entityType);
        if (nameColumn == null) {
            throw new RuntimeException("Name column is not defined for entity type: " + entityType);
        }
        return nameColumn;
    }

    private static final class NodeKey {
        final String id;
        final String type;

        NodeKey(String id, String type) {
            this.id = id;
            this.type = type;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof NodeKey)) return false;
            NodeKey other = (NodeKey) o;
            return Objects.equals(id, other.id) && Objects.equals(type, other.type);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, type);
        }
    }

    private static final class ResolvedKey {
        final String entityId;
        final String entityType;
        final String parentId;

        ResolvedKey(String entityId, String entityType, String parentId) {
            this.entityId = entityId;
            this.entityType = entityType;
            this.parentId = parentId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ResolvedKey)) return false;
            ResolvedKey other = (ResolvedKey) o;
            return Objects.equals(entityId, other.entityId)
                    && Objects.equals(entityType, other.entityType)
                    && Objects.equals(parentId, other.parentId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(entityId, entityType, parentId);
        }
    }

    private static final class ResolvedRelatedEntity {
        final String entityId;
        final String entityType;
        final String parentId;

        ResolvedRelatedEntity(String entityId, String entityType, String parentId) {
            this.entityId = entityId;
            this.entityType = entityType;
            this.parentId = parentId;
        }
    }

}
