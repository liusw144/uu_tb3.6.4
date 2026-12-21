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
package org.thingsboard.server.dao.mysql.ota;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.thingsboard.server.common.data.id.DeviceProfileId;
import org.thingsboard.server.common.data.id.OtaPackageId;
import org.thingsboard.server.common.data.ota.OtaPackageType;
import org.thingsboard.server.dao.sql.ota.JpaOtaPackageInfoDao;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

@Component
@SqlDao
@MySqlDao
public class MySqlOtaPackageInfoDao extends JpaOtaPackageInfoDao {

    @Autowired
    private MySqlOtaPackageInfoRepository mySqlOtaPackageInfoRepository;

    @Override
    public boolean isOtaPackageUsed(OtaPackageId otaPackageId, OtaPackageType otaPackageType, DeviceProfileId deviceProfileId) {
        return mySqlOtaPackageInfoRepository.countOtaPackageUsed(
                otaPackageId.getId(), deviceProfileId.getId(), otaPackageType.name()) > 0;
    }

}
