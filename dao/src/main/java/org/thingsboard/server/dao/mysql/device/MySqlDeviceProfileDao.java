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
package org.thingsboard.server.dao.mysql.device;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.dao.sql.device.JpaDeviceProfileDao;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.util.UUID;

/**
 * MySQL-specific DeviceProfileDao override.
 * Breaks the InnoDB circular FK cascade between {@code device_profile.firmware_id/software_id -> ota_package.id}
 * and {@code ota_package.device_profile_id -> device_profile.id ON DELETE CASCADE} before deleting a profile.
 */
@Component
@SqlDao
@MySqlDao
public class MySqlDeviceProfileDao extends JpaDeviceProfileDao {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public boolean removeById(TenantId tenantId, UUID id) {
        if (id != null) {
            jdbcTemplate.update("UPDATE device_profile SET firmware_id = NULL, software_id = NULL WHERE id = ?", id.toString());
        }
        return super.removeById(tenantId, id);
    }

}
