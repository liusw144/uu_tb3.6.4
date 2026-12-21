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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.stereotype.Component;
import org.thingsboard.server.common.data.EntitySubtype;
import org.thingsboard.server.common.data.alarm.AlarmApiCallResult;
import org.thingsboard.server.common.data.alarm.AlarmCreateOrUpdateActiveRequest;
import org.thingsboard.server.common.data.alarm.AlarmUpdateRequest;
import org.thingsboard.server.common.data.id.AlarmId;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.id.UserId;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.dao.sql.alarm.JpaAlarmDao;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Component
@SqlDao
@MySqlDao
public class MySqlAlarmDao extends JpaAlarmDao {

    private static final int MAX_LOCK_RETRIES = 3;

    @Autowired
    private MySqlAlarmAtomicOperations alarmAtomicOperations;

    @Override
    public AlarmApiCallResult createOrUpdateActiveAlarm(AlarmCreateOrUpdateActiveRequest request, boolean alarmCreationEnabled) {
        return executeWithDeadlockRetry(() -> alarmAtomicOperations.createOrUpdateActiveAlarm(request, alarmCreationEnabled));
    }

    @Override
    public AlarmApiCallResult updateAlarm(AlarmUpdateRequest request) {
        return executeWithDeadlockRetry(() -> alarmAtomicOperations.updateAlarm(request));
    }

    @Override
    public AlarmApiCallResult acknowledgeAlarm(TenantId tenantId, AlarmId id, long ackTs) {
        return executeWithDeadlockRetry(() -> alarmAtomicOperations.acknowledgeAlarm(tenantId, id, ackTs));
    }

    @Override
    public AlarmApiCallResult clearAlarm(TenantId tenantId, AlarmId id, long clearTs, JsonNode details) {
        return executeWithDeadlockRetry(() -> alarmAtomicOperations.clearAlarm(tenantId, id, clearTs, details));
    }

    @Override
    public AlarmApiCallResult assignAlarm(TenantId tenantId, AlarmId id, UserId assigneeId, long assignTime) {
        return executeWithDeadlockRetry(() -> alarmAtomicOperations.assignAlarm(tenantId, id, assigneeId, assignTime));
    }

    @Override
    public AlarmApiCallResult unassignAlarm(TenantId tenantId, AlarmId id, long unassignTime) {
        return executeWithDeadlockRetry(() -> alarmAtomicOperations.unassignAlarm(tenantId, id, unassignTime));
    }

    @Override
    public PageData<EntitySubtype> findTenantAlarmTypes(UUID tenantId, PageLink pageLink) {
        return alarmAtomicOperations.findTenantAlarmTypes(tenantId, pageLink);
    }

    @Override
    public boolean removeAlarmTypesIfNoAlarmsPresent(UUID tenantId, Set<String> types) {
        return alarmAtomicOperations.removeAlarmTypesIfNoAlarmsPresent(tenantId, types);
    }

    private <T> T executeWithDeadlockRetry(Supplier<T> action) {
        int attempt = 0;
        while (true) {
            try {
                return action.get();
            } catch (DeadlockLoserDataAccessException | CannotAcquireLockException e) {
                attempt++;
                if (attempt >= MAX_LOCK_RETRIES) {
                    throw e;
                }
                log.debug("Retrying MySQL alarm operation after lock contention (attempt {}/{}): {}", attempt, MAX_LOCK_RETRIES, e.getMessage());
            }
        }
    }

}
