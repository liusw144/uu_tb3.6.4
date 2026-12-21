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
package org.thingsboard.server.dao.mysql.event;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.event.ErrorEventFilter;
import org.thingsboard.server.common.data.event.Event;
import org.thingsboard.server.common.data.event.EventFilter;
import org.thingsboard.server.common.data.event.LifeCycleEventFilter;
import org.thingsboard.server.common.data.event.RuleChainDebugEventFilter;
import org.thingsboard.server.common.data.event.RuleNodeDebugEventFilter;
import org.thingsboard.server.common.data.event.StatisticsEventFilter;
import org.thingsboard.server.common.data.msg.TbNodeConnectionType;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.TimePageLink;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.model.sql.EventEntity;
import org.thingsboard.server.dao.sql.event.JpaBaseEventDao;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.util.UUID;

@Component
@SqlDao
@MySqlDao
public class MySqlBaseEventDao extends JpaBaseEventDao {

    @Autowired
    private MySqlErrorEventRepository mySqlErrorEventRepository;

    @Autowired
    private MySqlLifecycleEventRepository mySqlLifecycleEventRepository;

    @Autowired
    private MySqlRuleChainDebugEventRepository mySqlRuleChainDebugEventRepository;

    @Autowired
    private MySqlRuleNodeDebugEventRepository mySqlRuleNodeDebugEventRepository;

    @Autowired
    private MySqlStatisticsEventRepository mySqlStatisticsEventRepository;

    @Override
    public PageData<? extends Event> findEventByFilter(UUID tenantId, UUID entityId, EventFilter eventFilter, TimePageLink pageLink) {
        if (!eventFilter.isNotEmpty()) {
            return findEvents(tenantId, entityId, eventFilter.getEventType(), pageLink);
        }
        switch (eventFilter.getEventType()) {
            case DEBUG_RULE_NODE: {
                RuleNodeDebugEventFilter f = (RuleNodeDebugEventFilter) eventFilter;
                validateUuid(f.getEntityId(), "Entity Id");
                validateUuid(f.getMsgId(), "Message Id");
                return DaoUtil.toPageData(mySqlRuleNodeDebugEventRepository.findEvents(
                        tenantId, entityId, pageLink.getStartTime(), pageLink.getEndTime(),
                        f.getServer(), f.getMsgDirectionType(), f.getEntityId(), f.getEntityType(),
                        f.getMsgId(), f.getMsgType(), f.getRelationType(), f.getDataSearch(),
                        f.getMetadataSearch(), f.isError(), f.getErrorStr(),
                        DaoUtil.toPageable(pageLink, EventEntity.eventColumnMap)));
            }
            case DEBUG_RULE_CHAIN: {
                RuleChainDebugEventFilter f = (RuleChainDebugEventFilter) eventFilter;
                return DaoUtil.toPageData(mySqlRuleChainDebugEventRepository.findEvents(
                        tenantId, entityId, pageLink.getStartTime(), pageLink.getEndTime(),
                        f.getServer(), f.getMessage(), f.isError(), f.getErrorStr(),
                        DaoUtil.toPageable(pageLink, EventEntity.eventColumnMap)));
            }
            case LC_EVENT: {
                LifeCycleEventFilter f = (LifeCycleEventFilter) eventFilter;
                boolean statusFilterEnabled = !StringUtils.isEmpty(f.getStatus());
                boolean statusFilter = statusFilterEnabled && f.getStatus().equalsIgnoreCase(TbNodeConnectionType.SUCCESS);
                return DaoUtil.toPageData(mySqlLifecycleEventRepository.findEvents(
                        tenantId, entityId, pageLink.getStartTime(), pageLink.getEndTime(),
                        f.getServer(), f.getEvent(), statusFilterEnabled, statusFilter, f.getErrorStr(),
                        DaoUtil.toPageable(pageLink, EventEntity.eventColumnMap)));
            }
            case ERROR: {
                ErrorEventFilter f = (ErrorEventFilter) eventFilter;
                return DaoUtil.toPageData(mySqlErrorEventRepository.findEvents(
                        tenantId, entityId, pageLink.getStartTime(), pageLink.getEndTime(),
                        f.getServer(), f.getMethod(), f.getErrorStr(),
                        DaoUtil.toPageable(pageLink, EventEntity.eventColumnMap)));
            }
            case STATS: {
                StatisticsEventFilter f = (StatisticsEventFilter) eventFilter;
                return DaoUtil.toPageData(mySqlStatisticsEventRepository.findEvents(
                        tenantId, entityId, pageLink.getStartTime(), pageLink.getEndTime(),
                        f.getServer(), f.getMinMessagesProcessed(), f.getMaxMessagesProcessed(),
                        f.getMinErrorsOccurred(), f.getMaxErrorsOccurred(),
                        DaoUtil.toPageable(pageLink, EventEntity.eventColumnMap)));
            }
            default:
                throw new RuntimeException("Not supported event type: " + eventFilter.getEventType());
        }
    }

    @Override
    public void removeEvents(UUID tenantId, UUID entityId, EventFilter eventFilter, Long startTime, Long endTime) {
        if (!eventFilter.isNotEmpty()) {
            super.removeEvents(tenantId, entityId, eventFilter, startTime, endTime);
            return;
        }
        switch (eventFilter.getEventType()) {
            case DEBUG_RULE_NODE: {
                RuleNodeDebugEventFilter f = (RuleNodeDebugEventFilter) eventFilter;
                validateUuid(f.getEntityId(), "Entity Id");
                validateUuid(f.getMsgId(), "Message Id");
                mySqlRuleNodeDebugEventRepository.removeEvents(
                        tenantId, entityId, startTime, endTime,
                        f.getServer(), f.getMsgDirectionType(), f.getEntityId(), f.getEntityType(),
                        f.getMsgId(), f.getMsgType(), f.getRelationType(), f.getDataSearch(),
                        f.getMetadataSearch(), f.isError(), f.getErrorStr());
                break;
            }
            case DEBUG_RULE_CHAIN: {
                RuleChainDebugEventFilter f = (RuleChainDebugEventFilter) eventFilter;
                mySqlRuleChainDebugEventRepository.removeEvents(
                        tenantId, entityId, startTime, endTime,
                        f.getServer(), f.getMessage(), f.isError(), f.getErrorStr());
                break;
            }
            case LC_EVENT: {
                LifeCycleEventFilter f = (LifeCycleEventFilter) eventFilter;
                boolean statusFilterEnabled = !StringUtils.isEmpty(f.getStatus());
                boolean statusFilter = statusFilterEnabled && f.getStatus().equalsIgnoreCase(TbNodeConnectionType.SUCCESS);
                mySqlLifecycleEventRepository.removeEvents(
                        tenantId, entityId, startTime, endTime,
                        f.getServer(), f.getEvent(), statusFilterEnabled, statusFilter, f.getErrorStr());
                break;
            }
            case ERROR: {
                ErrorEventFilter f = (ErrorEventFilter) eventFilter;
                mySqlErrorEventRepository.removeEvents(
                        tenantId, entityId, startTime, endTime,
                        f.getServer(), f.getMethod(), f.getErrorStr());
                break;
            }
            case STATS: {
                StatisticsEventFilter f = (StatisticsEventFilter) eventFilter;
                mySqlStatisticsEventRepository.removeEvents(
                        tenantId, entityId, startTime, endTime,
                        f.getServer(), f.getMinMessagesProcessed(), f.getMaxMessagesProcessed(),
                        f.getMinErrorsOccurred(), f.getMaxErrorsOccurred());
                break;
            }
            default:
                throw new RuntimeException("Not supported event type: " + eventFilter.getEventType());
        }
    }

    private static void validateUuid(String src, String paramName) {
        if (!StringUtils.isEmpty(src)) {
            try {
                UUID.fromString(src);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Failed to convert " + paramName + " to UUID!");
            }
        }
    }

}
