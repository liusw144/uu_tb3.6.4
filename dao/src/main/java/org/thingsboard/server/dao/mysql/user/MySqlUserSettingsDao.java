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
package org.thingsboard.server.dao.mysql.user;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.settings.UserSettings;
import org.thingsboard.server.common.data.settings.UserSettingsType;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.sql.user.JpaUserSettingsDao;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.util.List;

@Component
@SqlDao
@MySqlDao
public class MySqlUserSettingsDao extends JpaUserSettingsDao {

    @Autowired
    private MySqlUserSettingsRepository mySqlUserSettingsRepository;

    @Override
    public List<UserSettings> findByTypeAndPath(TenantId tenantId, UserSettingsType type, String... path) {
        return DaoUtil.convertDataList(mySqlUserSettingsRepository.findByTypeAndPathExisting(type.name(), toJsonPath(path)));
    }

    private static String toJsonPath(String... path) {
        StringBuilder sb = new StringBuilder("$");
        if (path != null) {
            for (String segment : path) {
                String escaped = segment.replace("\\", "\\\\").replace("\"", "\\\"");
                sb.append(".\"").append(escaped).append("\"");
            }
        }
        return sb.toString();
    }

}
