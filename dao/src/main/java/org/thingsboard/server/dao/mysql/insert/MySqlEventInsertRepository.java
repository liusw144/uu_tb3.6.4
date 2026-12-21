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
package org.thingsboard.server.dao.mysql.insert;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.thingsboard.server.common.data.event.ErrorEvent;
import org.thingsboard.server.common.data.event.Event;
import org.thingsboard.server.common.data.event.EventType;
import org.thingsboard.server.common.data.event.LifecycleEvent;
import org.thingsboard.server.common.data.event.RuleChainDebugEvent;
import org.thingsboard.server.common.data.event.RuleNodeDebugEvent;
import org.thingsboard.server.common.data.event.StatisticsEvent;
import org.thingsboard.server.dao.sql.event.EventInsertRepository;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import javax.annotation.PostConstruct;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Repository
@Transactional
@SqlDao
@MySqlDao
public class MySqlEventInsertRepository extends EventInsertRepository {

    private static final ThreadLocal<Pattern> PATTERN_THREAD_LOCAL =
            ThreadLocal.withInitial(() -> Pattern.compile(String.valueOf(Character.MIN_VALUE)));
    private static final String EMPTY_STR = "";

    private final Map<EventType, String> mysqlInsertStmtMap = new ConcurrentHashMap<>();

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Value("${sql.remove_null_chars:true}")
    private boolean removeNullChars;

    @Override
    @PostConstruct
    public void init() {
        mysqlInsertStmtMap.put(EventType.ERROR, "INSERT IGNORE INTO " + EventType.ERROR.getTable() +
                " (id, tenant_id, ts, entity_id, service_id, e_method, e_error) VALUES (?, ?, ?, ?, ?, ?, ?)");
        mysqlInsertStmtMap.put(EventType.LC_EVENT, "INSERT IGNORE INTO " + EventType.LC_EVENT.getTable() +
                " (id, tenant_id, ts, entity_id, service_id, e_type, e_success, e_error) VALUES (?, ?, ?, ?, ?, ?, ?, ?)");
        mysqlInsertStmtMap.put(EventType.STATS, "INSERT IGNORE INTO " + EventType.STATS.getTable() +
                " (id, tenant_id, ts, entity_id, service_id, e_messages_processed, e_errors_occurred) VALUES (?, ?, ?, ?, ?, ?, ?)");
        mysqlInsertStmtMap.put(EventType.DEBUG_RULE_NODE, "INSERT IGNORE INTO " + EventType.DEBUG_RULE_NODE.getTable() +
                " (id, tenant_id, ts, entity_id, service_id, e_type, e_entity_id, e_entity_type, e_msg_id, e_msg_type, e_data_type, e_relation_type, e_data, e_metadata, e_error) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
        mysqlInsertStmtMap.put(EventType.DEBUG_RULE_CHAIN, "INSERT IGNORE INTO " + EventType.DEBUG_RULE_CHAIN.getTable() +
                " (id, tenant_id, ts, entity_id, service_id, e_message, e_error) VALUES (?, ?, ?, ?, ?, ?, ?)");
    }

    @Override
    public void save(List<Event> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        Map<EventType, List<Event>> eventsByType = entities.stream()
                .collect(Collectors.groupingBy(Event::getType, Collectors.toList()));
        transactionTemplate.execute(new TransactionCallbackWithoutResult() {
            @Override
            protected void doInTransactionWithoutResult(TransactionStatus status) {
                for (var entry : eventsByType.entrySet()) {
                    jdbcTemplate.batchUpdate(mysqlInsertStmtMap.get(entry.getKey()),
                            getStatementSetter(entry.getKey(), entry.getValue()));
                }
            }
        });
    }

    private BatchPreparedStatementSetter getStatementSetter(EventType eventType, List<Event> events) {
        switch (eventType) {
            case ERROR:
                return new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        ErrorEvent event = (ErrorEvent) events.get(i);
                        setCommonFields(ps, event);
                        putString(ps, 6, event.getMethod());
                        putString(ps, 7, event.getError());
                    }

                    @Override
                    public int getBatchSize() {
                        return events.size();
                    }
                };
            case LC_EVENT:
                return new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        LifecycleEvent event = (LifecycleEvent) events.get(i);
                        setCommonFields(ps, event);
                        putString(ps, 6, event.getLcEventType());
                        ps.setBoolean(7, event.isSuccess());
                        putString(ps, 8, event.getError());
                    }

                    @Override
                    public int getBatchSize() {
                        return events.size();
                    }
                };
            case STATS:
                return new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        StatisticsEvent event = (StatisticsEvent) events.get(i);
                        setCommonFields(ps, event);
                        ps.setLong(6, event.getMessagesProcessed());
                        ps.setLong(7, event.getErrorsOccurred());
                    }

                    @Override
                    public int getBatchSize() {
                        return events.size();
                    }
                };
            case DEBUG_RULE_NODE:
                return new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        RuleNodeDebugEvent event = (RuleNodeDebugEvent) events.get(i);
                        setCommonFields(ps, event);
                        putString(ps, 6, event.getEventType());
                        putUuid(ps, 7, event.getEventEntity() != null ? event.getEventEntity().getId() : null);
                        putString(ps, 8, event.getEventEntity() != null ? event.getEventEntity().getEntityType().name() : null);
                        putUuid(ps, 9, event.getMsgId());
                        putString(ps, 10, event.getMsgType());
                        putString(ps, 11, event.getDataType());
                        putString(ps, 12, event.getRelationType());
                        putString(ps, 13, event.getData());
                        putString(ps, 14, event.getMetadata());
                        putString(ps, 15, event.getError());
                    }

                    @Override
                    public int getBatchSize() {
                        return events.size();
                    }
                };
            case DEBUG_RULE_CHAIN:
                return new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        RuleChainDebugEvent event = (RuleChainDebugEvent) events.get(i);
                        setCommonFields(ps, event);
                        putString(ps, 6, event.getMessage());
                        putString(ps, 7, event.getError());
                    }

                    @Override
                    public int getBatchSize() {
                        return events.size();
                    }
                };
            default:
                throw new RuntimeException(eventType + " support is not implemented!");
        }
    }

    private void setCommonFields(PreparedStatement ps, Event event) throws SQLException {
        putUuid(ps, 1, event.getId().getId());
        putUuid(ps, 2, event.getTenantId().getId());
        ps.setLong(3, event.getCreatedTime());
        putUuid(ps, 4, event.getEntityId());
        putString(ps, 5, event.getServiceId());
    }

    private void putString(PreparedStatement ps, int idx, String value) throws SQLException {
        if (value != null) {
            ps.setString(idx, replaceNullChars(value));
        } else {
            ps.setNull(idx, Types.VARCHAR);
        }
    }

    private void putUuid(PreparedStatement ps, int idx, UUID value) throws SQLException {
        if (value != null) {
            ps.setString(idx, value.toString());
        } else {
            ps.setNull(idx, Types.VARCHAR);
        }
    }

    private String replaceNullChars(String strValue) {
        if (removeNullChars && strValue != null) {
            return PATTERN_THREAD_LOCAL.get().matcher(strValue).replaceAll(EMPTY_STR);
        }
        return strValue;
    }

}
