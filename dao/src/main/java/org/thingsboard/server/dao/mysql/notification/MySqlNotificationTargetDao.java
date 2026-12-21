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
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.notification.NotificationType;
import org.thingsboard.server.common.data.notification.targets.NotificationTarget;
import org.thingsboard.server.common.data.notification.targets.platform.UsersFilterType;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.sql.notification.JpaNotificationTargetDao;
import org.thingsboard.server.dao.sql.notification.NotificationTargetRepository;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@SqlDao
@MySqlDao
public class MySqlNotificationTargetDao extends JpaNotificationTargetDao {

    private static final Map<String, String> NATIVE_COLUMN_MAP = Map.of(
            "createdTime", "created_time",
            "tenantId", "tenant_id",
            "externalId", "external_id"
    );

    private final MySqlNotificationTargetRepository mySqlNotificationTargetRepository;

    public MySqlNotificationTargetDao(NotificationTargetRepository notificationTargetRepository,
                                      MySqlNotificationTargetRepository mySqlNotificationTargetRepository) {
        super(notificationTargetRepository);
        this.mySqlNotificationTargetRepository = mySqlNotificationTargetRepository;
    }

    @Override
    public PageData<NotificationTarget> findByTenantIdAndSupportedNotificationTypeAndPageLink(TenantId tenantId, NotificationType notificationType, PageLink pageLink) {
        return DaoUtil.toPageData(mySqlNotificationTargetRepository.findByTenantIdAndSearchTextAndUsersFilterTypeIfPresent(
                tenantId.getId(),
                pageLink.getTextSearch(),
                Arrays.stream(UsersFilterType.values())
                        .filter(type -> notificationType != NotificationType.GENERAL || !type.isForRules())
                        .map(Enum::name).collect(Collectors.toList()),
                DaoUtil.toPageable(pageLink, NATIVE_COLUMN_MAP)));
    }

    @Override
    public List<NotificationTarget> findByTenantIdAndUsersFilterType(TenantId tenantId, UsersFilterType filterType) {
        return DaoUtil.convertDataList(mySqlNotificationTargetRepository.findByTenantIdAndSearchTextAndUsersFilterTypeIfPresent(
                tenantId.getId(), null,
                List.of(filterType.name()),
                DaoUtil.toPageable(new PageLink(Integer.MAX_VALUE), NATIVE_COLUMN_MAP)).getContent());
    }

}
