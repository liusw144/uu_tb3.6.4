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

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.CollectionUtils;
import org.thingsboard.server.common.data.EntityType;
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.alarm.AlarmSeverity;
import org.thingsboard.server.common.data.alarm.AlarmStatusFilter;
import org.thingsboard.server.common.data.id.CustomerId;
import org.thingsboard.server.common.data.id.EntityId;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.query.AlarmCountQuery;
import org.thingsboard.server.common.data.query.AlarmData;
import org.thingsboard.server.common.data.query.AlarmDataPageLink;
import org.thingsboard.server.common.data.query.AlarmDataQuery;
import org.thingsboard.server.common.data.query.EntityDataSortOrder;
import org.thingsboard.server.common.data.query.EntityKey;
import org.thingsboard.server.common.data.query.EntityKeyType;
import org.thingsboard.server.dao.model.ModelConstants;
import org.thingsboard.server.dao.sql.query.AlarmDataAdapter;
import org.thingsboard.server.dao.sql.query.AlarmQueryRepository;
import org.thingsboard.server.dao.sql.query.DefaultQueryLogComponent;
import org.thingsboard.server.dao.sql.query.QueryContext;
import org.thingsboard.server.dao.sql.query.QuerySecurityContext;
import org.thingsboard.server.dao.util.MySqlDao;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * MySQL 5.7 / 8.0 / 8.4 implementation of AlarmQueryRepository.
 * Fixes PG VALUES syntax, UUID VARCHAR binding, ILIKE -> LOWER LIKE, and
 * eliminates Duplicate column name 'id' in count derived tables.
 */
@Repository
@MySqlDao
@Slf4j
public class MySqlAlarmQueryRepository implements AlarmQueryRepository {

    private static final Map<String, String> alarmFieldColumnMap = new HashMap<>();

    private static final String ASSIGNEE_EMAIL_KEY = "assigneeEmail";
    private static final String ASSIGNEE_LAST_NAME_KEY = "assigneeLastName";
    private static final String ASSIGNEE_FIRST_NAME_KEY = "assigneeFirstName";
    private static final String ASSIGNEE_ID_KEY = "assigneeId";
    private static final String ASSIGNEE_KEY = "assignee";

    static {
        alarmFieldColumnMap.put("createdTime", ModelConstants.CREATED_TIME_PROPERTY);
        alarmFieldColumnMap.put("ackTs", ModelConstants.ALARM_ACK_TS_PROPERTY);
        alarmFieldColumnMap.put("ackTime", ModelConstants.ALARM_ACK_TS_PROPERTY);
        alarmFieldColumnMap.put("clearTs", ModelConstants.ALARM_CLEAR_TS_PROPERTY);
        alarmFieldColumnMap.put("clearTime", ModelConstants.ALARM_CLEAR_TS_PROPERTY);
        alarmFieldColumnMap.put("assignTime", ModelConstants.ALARM_ASSIGN_TS_PROPERTY);
        alarmFieldColumnMap.put("details", ModelConstants.ADDITIONAL_INFO_PROPERTY);
        alarmFieldColumnMap.put("endTs", ModelConstants.ALARM_END_TS_PROPERTY);
        alarmFieldColumnMap.put("endTime", ModelConstants.ALARM_END_TS_PROPERTY);
        alarmFieldColumnMap.put("startTs", ModelConstants.ALARM_START_TS_PROPERTY);
        alarmFieldColumnMap.put("startTime", ModelConstants.ALARM_START_TS_PROPERTY);
        alarmFieldColumnMap.put("acknowledged", ModelConstants.ALARM_ACKNOWLEDGED_PROPERTY);
        alarmFieldColumnMap.put("cleared", ModelConstants.ALARM_CLEARED_PROPERTY);
        alarmFieldColumnMap.put("type", ModelConstants.ALARM_TYPE_PROPERTY);
        alarmFieldColumnMap.put("severity", ModelConstants.ALARM_SEVERITY_PROPERTY);
        alarmFieldColumnMap.put("originatorId", ModelConstants.ALARM_ORIGINATOR_ID_PROPERTY);
        alarmFieldColumnMap.put("originatorType", ModelConstants.ALARM_ORIGINATOR_TYPE_PROPERTY);
        alarmFieldColumnMap.put(ASSIGNEE_ID_KEY, ModelConstants.ALARM_ASSIGNEE_ID_PROPERTY);
        alarmFieldColumnMap.put("originator", ModelConstants.ALARM_ORIGINATOR_NAME_PROPERTY);
        alarmFieldColumnMap.put("originatorLabel", ModelConstants.ALARM_ORIGINATOR_LABEL_PROPERTY);
        alarmFieldColumnMap.put(ASSIGNEE_FIRST_NAME_KEY, ModelConstants.ALARM_ASSIGNEE_FIRST_NAME_PROPERTY);
        alarmFieldColumnMap.put(ASSIGNEE_LAST_NAME_KEY, ModelConstants.ALARM_ASSIGNEE_LAST_NAME_PROPERTY);
        alarmFieldColumnMap.put(ASSIGNEE_EMAIL_KEY, ModelConstants.ALARM_ASSIGNEE_EMAIL_PROPERTY);
    }

    private static final String FIELDS_SELECTION = "SELECT a.id AS id," +
            " a.created_time AS created_time," +
            " a.ack_ts AS ack_ts," +
            " a.clear_ts AS clear_ts," +
            " a.assign_ts AS assign_ts," +
            " a.assignee_id AS assignee_id," +
            " a.additional_info AS additional_info," +
            " a.end_ts AS end_ts," +
            " a.originator_id AS originator_id," +
            " a.originator_type AS originator_type," +
            " a.propagate AS propagate," +
            " a.propagate_to_owner AS propagate_to_owner," +
            " a.propagate_to_tenant AS propagate_to_tenant," +
            " a.severity AS severity," +
            " a.start_ts AS start_ts," +
            " a.tenant_id AS tenant_id," +
            " a.customer_id AS customer_id," +
            " a.propagate_relation_types AS propagate_relation_types," +
            " a.type AS type," +
            " a.originator_name AS originator_name," +
            " a.originator_label AS originator_label," +
            " a.assignee_first_name AS assignee_first_name," +
            " a.assignee_last_name AS assignee_last_name," +
            " a.assignee_email AS assignee_email," +
            " a.cleared AS cleared," +
            " a.acknowledged AS acknowledged, ";

    private static final String JOIN_ENTITY_ALARMS = "INNER JOIN entity_alarm ea ON a.id = ea.alarm_id ";

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final DefaultQueryLogComponent queryLog;

    public MySqlAlarmQueryRepository(NamedParameterJdbcTemplate jdbcTemplate,
                                     TransactionTemplate transactionTemplate,
                                     DefaultQueryLogComponent queryLog) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.queryLog = queryLog;
    }

    @Override
    public PageData<AlarmData> findAlarmDataByQueryForEntities(TenantId tenantId, AlarmDataQuery query, Collection<EntityId> orderedEntityIds) {
        AlarmDataPageLink pageLink = query.getPageLink();
        if (CollectionUtils.isEmpty(orderedEntityIds)) {
            return AlarmDataAdapter.createAlarmData(pageLink, Collections.emptyList(), 0, orderedEntityIds);
        }
        return transactionTemplate.execute(trStatus -> {
            MySqlQueryContext ctx = new MySqlQueryContext(new QuerySecurityContext(tenantId, null, EntityType.ALARM));
            ctx.addUuidListParameter("entity_ids", orderedEntityIds.stream().map(EntityId::getId).collect(Collectors.toList()));
            StringBuilder selectPart = new StringBuilder(FIELDS_SELECTION);
            StringBuilder fromPart = new StringBuilder(" FROM alarm_info a ");
            StringBuilder wherePart = new StringBuilder(" WHERE ");
            StringBuilder sortPart = new StringBuilder(" ORDER BY ");
            StringBuilder joinPart = new StringBuilder();
            boolean addAnd = false;

            if (pageLink.isSearchPropagatedAlarms()) {
                selectPart.append(" ea.entity_id AS entity_id ");
                fromPart.append(JOIN_ENTITY_ALARMS);
                ctx.addUuidParameter("permissions_tenant_id", tenantId.getId());
                wherePart.append(" a.tenant_id = :permissions_tenant_id AND ea.tenant_id = :permissions_tenant_id ");
                addAnd = true;
            } else {
                selectPart.append(" a.originator_id AS entity_id ");
            }

            EntityDataSortOrder sortOrder = pageLink.getSortOrder();
            if (sortOrder != null && EntityKeyType.ALARM_FIELD.equals(sortOrder.getKey().getType()) && ASSIGNEE_KEY.equalsIgnoreCase(sortOrder.getKey().getKey())) {
                sortOrder = new EntityDataSortOrder(new EntityKey(EntityKeyType.ALARM_FIELD, ASSIGNEE_EMAIL_KEY), sortOrder.getDirection());
            }

            List<EntityKey> alarmFields = new ArrayList<>();
            if (query.getAlarmFields() != null) {
                for (EntityKey key : query.getAlarmFields()) {
                    if (EntityKeyType.ALARM_FIELD.equals(key.getType()) && ASSIGNEE_KEY.equalsIgnoreCase(key.getKey())) {
                        alarmFields.add(new EntityKey(EntityKeyType.ALARM_FIELD, ASSIGNEE_ID_KEY));
                        alarmFields.add(new EntityKey(EntityKeyType.ALARM_FIELD, ASSIGNEE_FIRST_NAME_KEY));
                        alarmFields.add(new EntityKey(EntityKeyType.ALARM_FIELD, ASSIGNEE_LAST_NAME_KEY));
                        alarmFields.add(new EntityKey(EntityKeyType.ALARM_FIELD, ASSIGNEE_EMAIL_KEY));
                    } else {
                        alarmFields.add(key);
                    }
                }
            }

            String textSearchQuery = buildTextSearchQuery(ctx, alarmFields, pageLink.getTextSearch());
            boolean hasPriorityJoin = false;
            if (sortOrder != null && sortOrder.getKey().getType().equals(EntityKeyType.ALARM_FIELD)) {
                String sortOrderKey = sortOrder.getKey().getKey();
                if ("status".equalsIgnoreCase(sortOrderKey)) {
                    selectPart.append(", a.status AS status ");
                }
                sortPart.append(alarmFieldColumnMap.getOrDefault(sortOrderKey, sortOrderKey))
                        .append(" ").append(sortOrder.getDirection().name());
                if (pageLink.isSearchPropagatedAlarms()) {
                    wherePart.append(" AND ea.entity_id IN (:entity_ids)");
                } else {
                    addAndIfNeeded(wherePart, addAnd);
                    addAnd = true;
                    wherePart.append(" a.originator_id IN (:entity_ids)");
                }
            } else {
                hasPriorityJoin = true;
                joinPart.append(" INNER JOIN (");
                int entityIdIdx = 0;
                for (EntityId entityId : orderedEntityIds) {
                    if (entityIdIdx > 0) {
                        joinPart.append(" UNION ALL ");
                    }
                    // Use non-colliding column alias e_id (not 'id') so derived table count queries never fail with Error 1060
                    joinPart.append("SELECT '").append(entityId.getId().toString()).append("' AS e_id, ")
                            .append(entityIdIdx).append(" AS e_priority");
                    entityIdIdx++;
                }
                joinPart.append(") e ");
                if (pageLink.isSearchPropagatedAlarms()) {
                    if (textSearchQuery.isEmpty()) {
                        joinPart.append("ON ea.entity_id = e.e_id");
                    } else {
                        joinPart.append("ON a.entity_id = e.e_id");
                    }
                } else {
                    joinPart.append("ON a.originator_id = e.e_id");
                }
                sortPart.append("e.e_priority");
            }

            long startTs;
            long endTs;
            if (pageLink.getTimeWindow() > 0) {
                endTs = System.currentTimeMillis();
                startTs = endTs - pageLink.getTimeWindow();
            } else {
                startTs = pageLink.getStartTs();
                endTs = pageLink.getEndTs();
            }

            if (startTs > 0) {
                addAndIfNeeded(wherePart, addAnd);
                addAnd = true;
                ctx.addLongParameter("startTime", startTs);
                wherePart.append("a.created_time >= :startTime");
                if (pageLink.isSearchPropagatedAlarms()) {
                    wherePart.append(" AND ea.created_time >= :startTime");
                }
            }

            if (endTs > 0) {
                addAndIfNeeded(wherePart, addAnd);
                addAnd = true;
                ctx.addLongParameter("endTime", endTs);
                wherePart.append("a.created_time <= :endTime");
                if (pageLink.isSearchPropagatedAlarms()) {
                    wherePart.append(" AND ea.created_time <= :endTime");
                }
            }

            if (pageLink.getTypeList() != null && !pageLink.getTypeList().isEmpty()) {
                addAndIfNeeded(wherePart, addAnd);
                addAnd = true;
                ctx.addStringListParameter("alarmTypes", pageLink.getTypeList());
                wherePart.append("a.type IN (:alarmTypes)");
                if (pageLink.isSearchPropagatedAlarms()) {
                    wherePart.append(" AND ea.alarm_type IN (:alarmTypes)");
                }
            }

            if (pageLink.getSeverityList() != null && !pageLink.getSeverityList().isEmpty()) {
                addAndIfNeeded(wherePart, addAnd);
                addAnd = true;
                ctx.addStringListParameter("alarmSeverities", pageLink.getSeverityList().stream().map(AlarmSeverity::name).collect(Collectors.toList()));
                wherePart.append("a.severity IN (:alarmSeverities)");
            }

            AlarmStatusFilter asf = AlarmStatusFilter.from(pageLink.getStatusList());
            if (asf.hasAnyFilter()) {
                if (asf.hasAckFilter()) {
                    addAndIfNeeded(wherePart, addAnd);
                    addAnd = true;
                    ctx.addBooleanParameter("ackStatus", asf.getAckFilter());
                    wherePart.append(" a.acknowledged = :ackStatus");
                }
                if (asf.hasClearFilter()) {
                    addAndIfNeeded(wherePart, addAnd);
                    addAnd = true;
                    ctx.addBooleanParameter("clearStatus", asf.getClearFilter());
                    wherePart.append(" a.cleared = :clearStatus");
                }
            }

            if (pageLink.getAssigneeId() != null) {
                addAndIfNeeded(wherePart, addAnd);
                addAnd = true;
                ctx.addUuidParameter("assigneeId", pageLink.getAssigneeId().getId());
                wherePart.append(" a.assignee_id = :assigneeId");
            }

            if (!addAnd) {
                wherePart.append(" 1 = 1 ");
            }

            String baseSelectFrom = selectPart.toString() + fromPart;
            String mainQuery;
            if (textSearchQuery.isEmpty()) {
                mainQuery = baseSelectFrom + joinPart + wherePart;
            } else {
                String outerSelect = hasPriorityJoin ? "SELECT a.*, e.e_priority" : "SELECT a.*";
                mainQuery = String.format("%s FROM (%s%s) a %s WHERE %s", outerSelect, baseSelectFrom, wherePart, joinPart, textSearchQuery);
            }
            String countQuery = String.format("SELECT COUNT(*) FROM (%s) result", mainQuery);
            long queryTs = System.currentTimeMillis();
            int totalElements;
            try {
                Integer cnt = jdbcTemplate.queryForObject(countQuery, ctx, Integer.class);
                totalElements = cnt != null ? cnt : 0;
            } finally {
                queryLog.logQuery(ctx, countQuery, System.currentTimeMillis() - queryTs);
            }
            if (totalElements == 0) {
                return AlarmDataAdapter.createAlarmData(pageLink, Collections.emptyList(), totalElements, orderedEntityIds);
            }

            String dataQuery = mainQuery + sortPart;
            int startIndex = pageLink.getPageSize() * pageLink.getPage();
            if (pageLink.getPageSize() > 0) {
                dataQuery = String.format("%s LIMIT %s OFFSET %s", dataQuery, pageLink.getPageSize(), startIndex);
            }
            queryTs = System.currentTimeMillis();
            List<Map<String, Object>> rows;
            try {
                rows = jdbcTemplate.queryForList(dataQuery, ctx);
            } finally {
                queryLog.logQuery(ctx, dataQuery, System.currentTimeMillis() - queryTs);
            }
            return AlarmDataAdapter.createAlarmData(pageLink, rows, totalElements, orderedEntityIds);
        });
    }

    @Override
    public long countAlarmsByQuery(TenantId tenantId, CustomerId customerId, AlarmCountQuery query) {
        MySqlQueryContext ctx = new MySqlQueryContext(new QuerySecurityContext(tenantId, null, EntityType.ALARM));

        if (query.isSearchPropagatedAlarms()) {
            ctx.append("SELECT COUNT(DISTINCT a.id) FROM alarm_info a ");
            ctx.append(JOIN_ENTITY_ALARMS);
            ctx.append("WHERE a.tenant_id = :tenantId AND ea.tenant_id = :tenantId");
            ctx.addUuidParameter("tenantId", tenantId.getId());
            if (customerId != null && !customerId.isNullUid()) {
                ctx.append(" AND a.customer_id = :customerId AND ea.customer_id = :customerId");
                ctx.addUuidParameter("customerId", customerId.getId());
            }
        } else {
            ctx.append("SELECT COUNT(a.id) FROM alarm_info a ");
            ctx.append("WHERE a.tenant_id = :tenantId");
            ctx.addUuidParameter("tenantId", tenantId.getId());
            if (customerId != null && !customerId.isNullUid()) {
                ctx.append(" AND a.customer_id = :customerId");
                ctx.addUuidParameter("customerId", customerId.getId());
            }
        }

        long startTs;
        long endTs;
        if (query.getTimeWindow() > 0) {
            endTs = System.currentTimeMillis();
            startTs = endTs - query.getTimeWindow();
        } else {
            startTs = query.getStartTs();
            endTs = query.getEndTs();
        }

        if (startTs > 0) {
            ctx.append(" AND a.created_time >= :startTime");
            ctx.addLongParameter("startTime", startTs);
            if (query.isSearchPropagatedAlarms()) {
                ctx.append(" AND ea.created_time >= :startTime");
            }
        }

        if (endTs > 0) {
            ctx.append(" AND a.created_time <= :endTime");
            ctx.addLongParameter("endTime", endTs);
            if (query.isSearchPropagatedAlarms()) {
                ctx.append(" AND ea.created_time <= :endTime");
            }
        }

        if (!CollectionUtils.isEmpty(query.getTypeList())) {
            ctx.append(" AND a.type IN (:alarmTypes)");
            ctx.addStringListParameter("alarmTypes", query.getTypeList());
            if (query.isSearchPropagatedAlarms()) {
                ctx.append(" AND ea.alarm_type IN (:alarmTypes)");
            }
        }

        if (query.getSeverityList() != null && !query.getSeverityList().isEmpty()) {
            ctx.append(" AND a.severity IN (:alarmSeverities)");
            ctx.addStringListParameter("alarmSeverities", query.getSeverityList().stream().map(AlarmSeverity::name).collect(Collectors.toList()));
        }

        AlarmStatusFilter asf = AlarmStatusFilter.from(query.getStatusList());
        if (asf.hasAnyFilter()) {
            if (asf.hasAckFilter()) {
                ctx.append(" AND a.acknowledged = :ackStatus");
                ctx.addBooleanParameter("ackStatus", asf.getAckFilter());
            }
            if (asf.hasClearFilter()) {
                ctx.append(" AND a.cleared = :clearStatus");
                ctx.addBooleanParameter("clearStatus", asf.getClearFilter());
            }
        }

        if (query.getAssigneeId() != null) {
            ctx.addUuidParameter("assigneeId", query.getAssigneeId().getId());
            ctx.append(" AND a.assignee_id = :assigneeId");
        }

        return transactionTemplate.execute(trStatus -> {
            long queryTs = System.currentTimeMillis();
            try {
                Long cnt = jdbcTemplate.queryForObject(ctx.getQuery(), ctx, Long.class);
                return cnt != null ? cnt : 0L;
            } finally {
                queryLog.logQuery(ctx, ctx.getQuery(), System.currentTimeMillis() - queryTs);
            }
        });
    }

    private String buildTextSearchQuery(QueryContext ctx, List<EntityKey> selectionMapping, String searchText) {
        if (!StringUtils.isEmpty(searchText) && selectionMapping != null && !selectionMapping.isEmpty()) {
            String lowerSearchText = searchText.toLowerCase();
            List<String> searchPredicates = selectionMapping.stream()
                    .map(mapping -> alarmFieldColumnMap.get(mapping.getKey()))
                    .filter(Objects::nonNull)
                    .distinct()
                    .map(col -> {
                        String paramName = col + "_lowerSearchText";
                        ctx.addStringParameter(paramName, lowerSearchText);
                        return String.format("LOWER(CAST(a.%s AS CHAR)) LIKE LOWER(CONCAT('%%', :%s, '%%'))", col, paramName);
                    })
                    .collect(Collectors.toList());
            return String.join(" OR ", searchPredicates);
        }
        return "";
    }

    private void addAndIfNeeded(StringBuilder wherePart, boolean addAnd) {
        if (addAnd) {
            wherePart.append(" AND ");
        }
    }

}
