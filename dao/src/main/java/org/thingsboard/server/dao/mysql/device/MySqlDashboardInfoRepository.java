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

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.thingsboard.server.dao.model.sql.DashboardInfoEntity;

import java.util.List;
import java.util.UUID;

public interface MySqlDashboardInfoRepository extends JpaRepository<DashboardInfoEntity, UUID> {

    @Query(nativeQuery = true,
            value = "SELECT * FROM dashboard d WHERE d.tenant_id = :tenantId " +
                    "AND (d.image = :imageLink OR LOWER(d.configuration) LIKE LOWER(CONCAT('%\"', :imageLink, '\"%'))) LIMIT :lmt")
    List<DashboardInfoEntity> findByTenantAndImageLink(@Param("tenantId") UUID tenantId, @Param("imageLink") String imageLink, @Param("lmt") int lmt);

    @Query(nativeQuery = true,
            value = "SELECT * FROM dashboard d WHERE d.image = :imageLink " +
                    "OR LOWER(d.configuration) LIKE LOWER(CONCAT('%\"', :imageLink, '\"%')) LIMIT :lmt")
    List<DashboardInfoEntity> findByImageLink(@Param("imageLink") String imageLink, @Param("lmt") int lmt);

}
