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
package org.thingsboard.server.dao.mysql.notification;

import org.springframework.stereotype.Component;
import org.thingsboard.server.common.data.id.NotificationTargetId;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.dao.sql.notification.JpaNotificationRuleDao;
import org.thingsboard.server.dao.sql.notification.NotificationRuleRepository;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

@Component
@SqlDao
@MySqlDao
public class MySqlNotificationRuleDao extends JpaNotificationRuleDao {

    private final MySqlNotificationRuleRepository mySqlNotificationRuleRepository;

    public MySqlNotificationRuleDao(NotificationRuleRepository notificationRuleRepository,
                                    MySqlNotificationRuleRepository mySqlNotificationRuleRepository) {
        super(notificationRuleRepository);
        this.mySqlNotificationRuleRepository = mySqlNotificationRuleRepository;
    }

    @Override
    public boolean existsByTenantIdAndTargetId(TenantId tenantId, NotificationTargetId targetId) {
        return mySqlNotificationRuleRepository.countByTenantIdAndRecipientsConfigContaining(
                tenantId.getId(), targetId.getId().toString()) > 0;
    }

}
