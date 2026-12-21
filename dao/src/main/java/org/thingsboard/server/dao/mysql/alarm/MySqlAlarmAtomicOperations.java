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
package org.thingsboard.server.dao.mysql.alarm;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.DigestUtils;
import org.thingsboard.common.util.JacksonUtil;
import org.thingsboard.server.common.data.EntitySubtype;
import org.thingsboard.server.common.data.EntityType;
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.alarm.Alarm;
import org.thingsboard.server.common.data.alarm.AlarmApiCallResult;
import org.thingsboard.server.common.data.alarm.AlarmAssignee;
import org.thingsboard.server.common.data.alarm.AlarmCreateOrUpdateActiveRequest;
import org.thingsboard.server.common.data.alarm.AlarmInfo;
import org.thingsboard.server.common.data.alarm.AlarmPropagationInfo;
import org.thingsboard.server.common.data.alarm.AlarmSeverity;
import org.thingsboard.server.common.data.alarm.AlarmUpdateRequest;
import org.thingsboard.server.common.data.id.AlarmId;
import org.thingsboard.server.common.data.id.CustomerId;
import org.thingsboard.server.common.data.id.EntityIdFactory;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.id.UserId;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.page.SortOrder;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.model.ModelConstants;
import org.thingsboard.server.dao.util.MySqlDao;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static org.thingsboard.server.dao.DaoUtil.convertTenantEntityTypesToDto;

/**
 * Pure Java transactional implementation of ThingsBoard's 6 atomic alarm operations
 * for MySQL 5.7 / 8.0 / 8.4 using SELECT ... FOR UPDATE (zero stored functions).
 */
@Slf4j
@Component
@MySqlDao
@RequiredArgsConstructor
public class MySqlAlarmAtomicOperations {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    private static final String SELECT_ACTIVE_FOR_UPDATE =
            "SELECT * FROM alarm WHERE originator_id = :oId AND type = :type AND cleared = 0 " +
                    "ORDER BY start_ts DESC LIMIT 1 FOR UPDATE";

    private static final String SELECT_BY_ID_FOR_UPDATE =
            "SELECT * FROM alarm WHERE id = :id AND tenant_id = :tId FOR UPDATE";

    private static final String SELECT_ALARM_INFO =
            "SELECT * FROM alarm_info WHERE id = :id AND tenant_id = :tId";

    private static final String INSERT_ALARM =
            "INSERT INTO alarm (tenant_id, customer_id, id, created_time, originator_id, originator_type, type, " +
                    "severity, start_ts, end_ts, additional_info, propagate, propagate_to_owner, propagate_to_tenant, " +
                    "propagate_relation_types, acknowledged, ack_ts, cleared, clear_ts, assignee_id, assign_ts) " +
                    "VALUES (:tId, :cId, :id, :createdTime, :oId, :oType, :type, :severity, :startTs, :endTs, " +
                    ":details, :propagate, :propagateToOwner, :propagateToTenant, :propagationTypes, " +
                    "0, 0, 0, 0, NULL, 0)";

    private static final String INSERT_ALARM_TYPE =
            "INSERT IGNORE INTO alarm_types (tenant_id, type) VALUES (:tId, :type)";

    private static final String UPDATE_ALARM_FIELDS =
            "UPDATE alarm SET severity = :severity, start_ts = :startTs, end_ts = :endTs, additional_info = :details, " +
                    "propagate = :propagate, propagate_to_owner = :propagateToOwner, " +
                    "propagate_to_tenant = :propagateToTenant, propagate_relation_types = :propagationTypes " +
                    "WHERE id = :id AND tenant_id = :tId";

    private static final int ADVISORY_LOCK_TIMEOUT_SECONDS = 10;

    /**
     * Serializes concurrent createOrUpdateActiveAlarm calls for the same (originatorId, type)
     * across both single-node and multi-node deployments using MySQL's session-level GET_LOCK()
     * on the same JDBC connection, committing BEFORE releasing the lock so READ-COMMITTED
     * transactions never create duplicate active uncleared alarms when no row exists yet.
     */
    public AlarmApiCallResult createOrUpdateActiveAlarm(AlarmCreateOrUpdateActiveRequest request, boolean alarmCreationEnabled) {
        String lockName = buildAlarmLockName(request.getOriginator().getId(), request.getType());
        return jdbcTemplate.getJdbcTemplate().execute((ConnectionCallback<AlarmApiCallResult>) conn -> {
            boolean lockAcquired = false;
            boolean prevAutoCommit = conn.getAutoCommit();
            int prevIsolation = conn.getTransactionIsolation();
            try {
                try (PreparedStatement lockPs = conn.prepareStatement("SELECT GET_LOCK(?, ?)")) {
                    lockPs.setString(1, lockName);
                    lockPs.setInt(2, ADVISORY_LOCK_TIMEOUT_SECONDS);
                    try (ResultSet rs = lockPs.executeQuery()) {
                        lockAcquired = rs.next() && rs.getInt(1) == 1;
                    }
                }
                if (!lockAcquired) {
                    throw new org.springframework.dao.CannotAcquireLockException(
                            "Timed out acquiring MySQL alarm lock [" + lockName + "]");
                }
                conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
                conn.setAutoCommit(false);
                NamedParameterJdbcTemplate txJdbc = new NamedParameterJdbcTemplate(new SingleConnectionDataSource(conn, true));
                AlarmApiCallResult result = doCreateOrUpdateActiveAlarm(txJdbc, request, alarmCreationEnabled);
                conn.commit();
                return result;
            } catch (Throwable ex) {
                if (!conn.getAutoCommit()) {
                    try {
                        conn.rollback();
                    } catch (SQLException rollbackEx) {
                        log.warn("Failed to rollback MySQL alarm transaction", rollbackEx);
                    }
                }
                if (ex instanceof RuntimeException) {
                    throw (RuntimeException) ex;
                }
                if (ex instanceof SQLException) {
                    throw (SQLException) ex;
                }
                throw new RuntimeException(ex);
            } finally {
                try {
                    conn.setAutoCommit(prevAutoCommit);
                } catch (SQLException ignored) {
                }
                try {
                    conn.setTransactionIsolation(prevIsolation);
                } catch (SQLException ignored) {
                }
                if (lockAcquired) {
                    try (PreparedStatement unlockPs = conn.prepareStatement("DO RELEASE_LOCK(?)")) {
                        unlockPs.setString(1, lockName);
                        unlockPs.execute();
                    } catch (SQLException unlockEx) {
                        log.warn("Failed to release MySQL alarm lock [{}]", lockName, unlockEx);
                    }
                }
            }
        });
    }

    private static String buildAlarmLockName(UUID originatorId, String type) {
        String key = originatorId.toString() + ":" + (type == null ? "" : type);
        return "tb_alm_" + DigestUtils.md5DigestAsHex(key.getBytes(StandardCharsets.UTF_8));
    }

    private AlarmApiCallResult doCreateOrUpdateActiveAlarm(NamedParameterJdbcTemplate txJdbc,
                                                           AlarmCreateOrUpdateActiveRequest request,
                                                           boolean alarmCreationEnabled) {
        UUID tenantId = request.getTenantId().getId();
        UUID rawCustomerId = request.getCustomerId() != null ? request.getCustomerId().getId() : CustomerId.NULL_UUID;
        UUID alarmId = request.getEdgeAlarmId() != null ? request.getEdgeAlarmId().getId() : UUID.randomUUID();
        long createdTime = System.currentTimeMillis();
        UUID originatorId = request.getOriginator().getId();
        int originatorType = request.getOriginator().getEntityType().ordinal();
        String type = request.getType();
        String severity = request.getSeverity().name();
        long startTs = request.getStartTs();
        long endTs = request.getEndTs();
        String details = getDetailsAsString(request.getDetails());
        AlarmPropagationInfo ap = getSafePropagationInfo(request.getPropagation());
        String propagationTypes = getPropagationTypes(ap);

        List<RawAlarmRow> existingList = txJdbc.query(
                SELECT_ACTIVE_FOR_UPDATE,
                new MapSqlParameterSource()
                        .addValue("oId", originatorId.toString())
                        .addValue("type", type),
                this::mapRawAlarmRow);

        if (existingList.isEmpty()) {
            if (!alarmCreationEnabled) {
                return AlarmApiCallResult.builder().successful(false).build();
            }
            String effectiveCustomerId = CustomerId.NULL_UUID.equals(rawCustomerId) ? null : rawCustomerId.toString();
            MapSqlParameterSource insertParams = new MapSqlParameterSource()
                    .addValue("tId", tenantId.toString())
                    .addValue("cId", effectiveCustomerId, Types.VARCHAR)
                    .addValue("id", alarmId.toString())
                    .addValue("createdTime", createdTime)
                    .addValue("oId", originatorId.toString())
                    .addValue("oType", originatorType)
                    .addValue("type", type)
                    .addValue("severity", severity)
                    .addValue("startTs", startTs)
                    .addValue("endTs", endTs)
                    .addValue("details", details)
                    .addValue("propagate", ap.isPropagate())
                    .addValue("propagateToOwner", ap.isPropagateToOwner())
                    .addValue("propagateToTenant", ap.isPropagateToTenant())
                    .addValue("propagationTypes", propagationTypes);
            txJdbc.update(INSERT_ALARM, insertParams);
            txJdbc.update(INSERT_ALARM_TYPE, new MapSqlParameterSource()
                    .addValue("tId", tenantId.toString())
                    .addValue("type", type));
            AlarmInfo info = findAlarmInfo(txJdbc, tenantId, alarmId);
            return AlarmApiCallResult.builder()
                    .successful(true)
                    .created(true)
                    .modified(true)
                    .alarm(info)
                    .build();
        } else {
            RawAlarmRow existing = existingList.get(0);
            boolean modified = hasMutableChanges(existing, severity, startTs, endTs, details, ap, propagationTypes);
            if (modified) {
                MapSqlParameterSource updateParams = new MapSqlParameterSource()
                        .addValue("id", existing.alarm.getUuidId().toString())
                        .addValue("tId", tenantId.toString())
                        .addValue("severity", severity)
                        .addValue("startTs", startTs)
                        .addValue("endTs", endTs)
                        .addValue("details", details)
                        .addValue("propagate", ap.isPropagate())
                        .addValue("propagateToOwner", ap.isPropagateToOwner())
                        .addValue("propagateToTenant", ap.isPropagateToTenant())
                        .addValue("propagationTypes", propagationTypes);
                txJdbc.update(UPDATE_ALARM_FIELDS, updateParams);
            }
            AlarmInfo info = findAlarmInfo(txJdbc, tenantId, existing.alarm.getUuidId());
            AlarmApiCallResult.AlarmApiCallResultBuilder builder = AlarmApiCallResult.builder()
                    .successful(true)
                    .modified(modified)
                    .alarm(info);
            if (modified) {
                builder.old(existing.alarm);
            }
            return builder.build();
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AlarmApiCallResult updateAlarm(AlarmUpdateRequest request) {
        UUID tenantId = request.getTenantId().getId();
        UUID alarmId = request.getAlarmId().getId();
        RawAlarmRow existing = lockAlarmById(tenantId, alarmId);
        if (existing == null) {
            return AlarmApiCallResult.builder().successful(false).build();
        }
        String severity = request.getSeverity().name();
        long startTs = request.getStartTs();
        long endTs = request.getEndTs();
        String details = getDetailsAsString(request.getDetails());
        AlarmPropagationInfo ap = getSafePropagationInfo(request.getPropagation());
        String propagationTypes = getPropagationTypes(ap);

        boolean modified = hasMutableChanges(existing, severity, startTs, endTs, details, ap, propagationTypes);
        if (modified) {
            MapSqlParameterSource updateParams = new MapSqlParameterSource()
                    .addValue("id", alarmId.toString())
                    .addValue("tId", tenantId.toString())
                    .addValue("severity", severity)
                    .addValue("startTs", startTs)
                    .addValue("endTs", endTs)
                    .addValue("details", details)
                    .addValue("propagate", ap.isPropagate())
                    .addValue("propagateToOwner", ap.isPropagateToOwner())
                    .addValue("propagateToTenant", ap.isPropagateToTenant())
                    .addValue("propagationTypes", propagationTypes);
            jdbcTemplate.update(UPDATE_ALARM_FIELDS, updateParams);
        }
        AlarmInfo info = findAlarmInfo(tenantId, alarmId);
        AlarmApiCallResult.AlarmApiCallResultBuilder builder = AlarmApiCallResult.builder()
                .successful(true)
                .modified(modified)
                .alarm(info);
        if (modified) {
            builder.old(existing.alarm);
        }
        return builder.build();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AlarmApiCallResult acknowledgeAlarm(TenantId tenantId, AlarmId id, long ackTs) {
        RawAlarmRow existing = lockAlarmById(tenantId.getId(), id.getId());
        if (existing == null) {
            return AlarmApiCallResult.builder().successful(false).build();
        }
        boolean modified = false;
        if (!existing.alarm.isAcknowledged()) {
            modified = true;
            jdbcTemplate.update(
                    "UPDATE alarm SET acknowledged = 1, ack_ts = :ts WHERE id = :id AND tenant_id = :tId",
                    new MapSqlParameterSource()
                            .addValue("ts", ackTs)
                            .addValue("id", id.getId().toString())
                            .addValue("tId", tenantId.getId().toString()));
        }
        AlarmInfo info = findAlarmInfo(tenantId.getId(), id.getId());
        return AlarmApiCallResult.builder()
                .successful(true)
                .modified(modified)
                .alarm(info)
                .old(existing.alarm)
                .build();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AlarmApiCallResult clearAlarm(TenantId tenantId, AlarmId id, long clearTs, JsonNode details) {
        RawAlarmRow existing = lockAlarmById(tenantId.getId(), id.getId());
        if (existing == null) {
            return AlarmApiCallResult.builder().successful(false).build();
        }
        boolean cleared = false;
        if (!existing.alarm.isCleared()) {
            cleared = true;
            if (details == null) {
                jdbcTemplate.update(
                        "UPDATE alarm SET cleared = 1, clear_ts = :ts WHERE id = :id AND tenant_id = :tId",
                        new MapSqlParameterSource()
                                .addValue("ts", clearTs)
                                .addValue("id", id.getId().toString())
                                .addValue("tId", tenantId.getId().toString()));
            } else {
                jdbcTemplate.update(
                        "UPDATE alarm SET cleared = 1, clear_ts = :ts, additional_info = :details WHERE id = :id AND tenant_id = :tId",
                        new MapSqlParameterSource()
                                .addValue("ts", clearTs)
                                .addValue("details", getDetailsAsString(details))
                                .addValue("id", id.getId().toString())
                                .addValue("tId", tenantId.getId().toString()));
            }
        }
        AlarmInfo info = findAlarmInfo(tenantId.getId(), id.getId());
        return AlarmApiCallResult.builder()
                .successful(true)
                .cleared(cleared)
                .modified(cleared)
                .alarm(info)
                .build();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AlarmApiCallResult assignAlarm(TenantId tenantId, AlarmId id, UserId assigneeId, long assignTime) {
        RawAlarmRow existing = lockAlarmById(tenantId.getId(), id.getId());
        if (existing == null) {
            return AlarmApiCallResult.builder().successful(false).build();
        }
        boolean modified = false;
        if (existing.alarm.getAssigneeId() == null || !existing.alarm.getAssigneeId().equals(assigneeId)) {
            modified = true;
            jdbcTemplate.update(
                    "UPDATE alarm SET assignee_id = :uId, assign_ts = :ts WHERE id = :id AND tenant_id = :tId",
                    new MapSqlParameterSource()
                            .addValue("uId", assigneeId.getId().toString())
                            .addValue("ts", assignTime)
                            .addValue("id", id.getId().toString())
                            .addValue("tId", tenantId.getId().toString()));
        }
        AlarmInfo info = findAlarmInfo(tenantId.getId(), id.getId());
        return AlarmApiCallResult.builder()
                .successful(true)
                .modified(modified)
                .alarm(info)
                .build();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AlarmApiCallResult unassignAlarm(TenantId tenantId, AlarmId id, long unassignTime) {
        RawAlarmRow existing = lockAlarmById(tenantId.getId(), id.getId());
        if (existing == null) {
            return AlarmApiCallResult.builder().successful(false).build();
        }
        boolean modified = false;
        if (existing.alarm.getAssigneeId() != null) {
            modified = true;
            jdbcTemplate.update(
                    "UPDATE alarm SET assignee_id = NULL, assign_ts = :ts WHERE id = :id AND tenant_id = :tId",
                    new MapSqlParameterSource()
                            .addValue("ts", unassignTime)
                            .addValue("id", id.getId().toString())
                            .addValue("tId", tenantId.getId().toString()));
        }
        AlarmInfo info = findAlarmInfo(tenantId.getId(), id.getId());
        return AlarmApiCallResult.builder()
                .successful(true)
                .modified(modified)
                .alarm(info)
                .build();
    }

    public PageData<EntitySubtype> findTenantAlarmTypes(UUID tenantId, PageLink pageLink) {
        String searchText = Objects.toString(pageLink.getTextSearch(), "");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId.toString())
                .addValue("searchText", searchText);
        Long totalObj = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM alarm_types WHERE tenant_id = :tenantId AND LOWER(type) LIKE LOWER(CONCAT('%', :searchText, '%'))",
                params, Long.class);
        long totalElements = totalObj != null ? totalObj : 0L;
        if (totalElements == 0) {
            return PageData.emptyPageData();
        }
        String direction = "ASC";
        if (pageLink.getSortOrder() != null && pageLink.getSortOrder().getDirection() == SortOrder.Direction.DESC) {
            direction = "DESC";
        }
        int pageSize = pageLink.getPageSize();
        int offset = pageLink.getPage() * pageSize;
        params.addValue("limit", pageSize).addValue("offset", offset);
        List<String> types = jdbcTemplate.queryForList(
                "SELECT type FROM alarm_types WHERE tenant_id = :tenantId AND LOWER(type) LIKE LOWER(CONCAT('%', :searchText, '%')) " +
                        "ORDER BY type " + direction + " LIMIT :limit OFFSET :offset",
                params, String.class);
        int totalPages = pageSize > 0 ? (int) Math.ceil((double) totalElements / pageSize) : 1;
        boolean hasNext = pageSize > 0 && totalElements > offset + types.size();
        List<EntitySubtype> data = convertTenantEntityTypesToDto(tenantId, EntityType.ALARM, types);
        return new PageData<>(data, totalPages, totalElements, hasNext);
    }

    @Transactional
    public boolean removeAlarmTypesIfNoAlarmsPresent(UUID tenantId, Set<String> types) {
        if (CollectionUtils.isEmpty(types)) {
            return false;
        }
        int deleted = jdbcTemplate.update(
                "DELETE at FROM alarm_types AS at " +
                        "WHERE NOT EXISTS (SELECT 1 FROM alarm AS a WHERE a.tenant_id = at.tenant_id AND a.type = at.type) " +
                        "AND at.tenant_id = :tenantId AND at.type IN (:types)",
                new MapSqlParameterSource()
                        .addValue("tenantId", tenantId.toString())
                        .addValue("types", types));
        return deleted > 0;
    }

    private RawAlarmRow lockAlarmById(UUID tenantId, UUID alarmId) {
        List<RawAlarmRow> rows = jdbcTemplate.query(
                SELECT_BY_ID_FOR_UPDATE,
                new MapSqlParameterSource()
                        .addValue("id", alarmId.toString())
                        .addValue("tId", tenantId.toString()),
                this::mapRawAlarmRow);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private AlarmInfo findAlarmInfo(UUID tenantId, UUID alarmId) {
        return findAlarmInfo(this.jdbcTemplate, tenantId, alarmId);
    }

    private AlarmInfo findAlarmInfo(NamedParameterJdbcTemplate targetJdbc, UUID tenantId, UUID alarmId) {
        List<AlarmInfo> rows = targetJdbc.query(
                SELECT_ALARM_INFO,
                new MapSqlParameterSource()
                        .addValue("id", alarmId.toString())
                        .addValue("tId", tenantId.toString()),
                this::mapAlarmInfo);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private boolean hasMutableChanges(RawAlarmRow existing, String severity, long startTs, long endTs,
                                      String details, AlarmPropagationInfo ap, String propagationTypes) {
        Alarm a = existing.alarm;
        return !Objects.equals(a.getSeverity().name(), severity)
                || a.getStartTs() != startTs
                || a.getEndTs() != endTs
                || !Objects.equals(existing.rawAdditionalInfo, details)
                || a.isPropagate() != ap.isPropagate()
                || a.isPropagateToOwner() != ap.isPropagateToOwner()
                || a.isPropagateToTenant() != ap.isPropagateToTenant()
                || !Objects.equals(existing.rawPropagateRelationTypes, propagationTypes);
    }

    private RawAlarmRow mapRawAlarmRow(ResultSet rs, int rowNum) throws SQLException {
        Alarm alarm = mapAlarm(rs);
        String rawDetails = rs.getString(ModelConstants.ADDITIONAL_INFO_PROPERTY);
        String rawPropagationTypes = rs.getString(ModelConstants.ALARM_PROPAGATE_RELATION_TYPES);
        return new RawAlarmRow(alarm, rawDetails, rawPropagationTypes);
    }

    private AlarmInfo mapAlarmInfo(ResultSet rs, int rowNum) throws SQLException {
        AlarmInfo info = new AlarmInfo(mapAlarm(rs));
        info.setOriginatorName(rs.getString(ModelConstants.ALARM_ORIGINATOR_NAME_PROPERTY));
        info.setOriginatorLabel(rs.getString(ModelConstants.ALARM_ORIGINATOR_LABEL_PROPERTY));
        if (info.getAssigneeId() != null) {
            AlarmAssignee assignee = AlarmAssignee.builder()
                    .id(info.getAssigneeId())
                    .firstName(rs.getString(ModelConstants.ALARM_ASSIGNEE_FIRST_NAME_PROPERTY))
                    .lastName(rs.getString(ModelConstants.ALARM_ASSIGNEE_LAST_NAME_PROPERTY))
                    .email(rs.getString(ModelConstants.ALARM_ASSIGNEE_EMAIL_PROPERTY))
                    .build();
            info.setAssignee(assignee);
        }
        return info;
    }

    private Alarm mapAlarm(ResultSet rs) throws SQLException {
        Alarm alarm = new Alarm(new AlarmId(DaoUtil.toUuid(rs.getObject(ModelConstants.ID_PROPERTY))));
        alarm.setCreatedTime(rs.getLong(ModelConstants.CREATED_TIME_PROPERTY));
        UUID tenantUuid = DaoUtil.toUuid(rs.getObject(ModelConstants.TENANT_ID_COLUMN));
        if (tenantUuid != null) {
            alarm.setTenantId(TenantId.fromUUID(tenantUuid));
        }
        UUID customerUuid = DaoUtil.toUuid(rs.getObject(ModelConstants.CUSTOMER_ID_PROPERTY));
        if (customerUuid != null) {
            alarm.setCustomerId(new CustomerId(customerUuid));
        }
        UUID assigneeUuid = DaoUtil.toUuid(rs.getObject(ModelConstants.ASSIGNEE_ID_PROPERTY));
        if (assigneeUuid != null) {
            alarm.setAssigneeId(new UserId(assigneeUuid));
        }
        alarm.setOriginator(EntityIdFactory.getByTypeAndUuid(
                rs.getInt(ModelConstants.ALARM_ORIGINATOR_TYPE_PROPERTY),
                rs.getString(ModelConstants.ALARM_ORIGINATOR_ID_PROPERTY)));
        alarm.setType(rs.getString(ModelConstants.ALARM_TYPE_PROPERTY));
        String sev = rs.getString(ModelConstants.ALARM_SEVERITY_PROPERTY);
        if (sev != null) {
            alarm.setSeverity(AlarmSeverity.valueOf(sev));
        }
        alarm.setAcknowledged(rs.getBoolean(ModelConstants.ALARM_ACKNOWLEDGED_PROPERTY));
        alarm.setCleared(rs.getBoolean(ModelConstants.ALARM_CLEARED_PROPERTY));
        alarm.setPropagate(rs.getBoolean(ModelConstants.ALARM_PROPAGATE_PROPERTY));
        alarm.setPropagateToOwner(rs.getBoolean(ModelConstants.ALARM_PROPAGATE_TO_OWNER_PROPERTY));
        alarm.setPropagateToTenant(rs.getBoolean(ModelConstants.ALARM_PROPAGATE_TO_TENANT_PROPERTY));
        alarm.setStartTs(rs.getLong(ModelConstants.ALARM_START_TS_PROPERTY));
        alarm.setEndTs(rs.getLong(ModelConstants.ALARM_END_TS_PROPERTY));
        alarm.setAckTs(rs.getLong(ModelConstants.ALARM_ACK_TS_PROPERTY));
        alarm.setClearTs(rs.getLong(ModelConstants.ALARM_CLEAR_TS_PROPERTY));
        alarm.setAssignTs(rs.getLong(ModelConstants.ALARM_ASSIGN_TS_PROPERTY));
        String detailsStr = rs.getString(ModelConstants.ADDITIONAL_INFO_PROPERTY);
        if (detailsStr != null) {
            alarm.setDetails(JacksonUtil.toJsonNode(detailsStr));
        }
        String propRelTypes = rs.getString(ModelConstants.ALARM_PROPAGATE_RELATION_TYPES);
        if (StringUtils.isNotEmpty(propRelTypes)) {
            alarm.setPropagateRelationTypes(Arrays.asList(propRelTypes.split(",")));
        } else {
            alarm.setPropagateRelationTypes(Collections.emptyList());
        }
        return alarm;
    }

    private static AlarmPropagationInfo getSafePropagationInfo(AlarmPropagationInfo ap) {
        return ap != null ? ap : AlarmPropagationInfo.EMPTY;
    }

    private static String getPropagationTypes(AlarmPropagationInfo ap) {
        if (!CollectionUtils.isEmpty(ap.getPropagateRelationTypes())) {
            return String.join(",", ap.getPropagateRelationTypes());
        }
        return "";
    }

    private static String getDetailsAsString(JsonNode details) {
        String detailsStr = JacksonUtil.toString(details);
        if (StringUtils.isEmpty(detailsStr)) {
            detailsStr = "{}";
        }
        return detailsStr;
    }

    private static final class RawAlarmRow {
        final Alarm alarm;
        final String rawAdditionalInfo;
        final String rawPropagateRelationTypes;

        RawAlarmRow(Alarm alarm, String rawAdditionalInfo, String rawPropagateRelationTypes) {
            this.alarm = alarm;
            this.rawAdditionalInfo = rawAdditionalInfo;
            this.rawPropagateRelationTypes = rawPropagateRelationTypes;
        }
    }

}
