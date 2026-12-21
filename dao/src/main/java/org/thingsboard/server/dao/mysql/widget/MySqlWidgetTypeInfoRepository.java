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
package org.thingsboard.server.dao.mysql.widget;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.thingsboard.server.dao.model.sql.WidgetTypeInfoEntity;

import java.util.List;
import java.util.UUID;

public interface MySqlWidgetTypeInfoRepository extends JpaRepository<WidgetTypeInfoEntity, UUID> {

    @Query(nativeQuery = true,
            value = "SELECT wti.* FROM widget_type_info_view wti " +
                    "INNER JOIN (SELECT id FROM widget_type WHERE tenant_id = :tenantId " +
                    "AND (image = :imageLink OR LOWER(descriptor) LIKE LOWER(CONCAT('%\"', :imageLink, '\"%'))) LIMIT :lmt) wt " +
                    "ON wti.id = wt.id")
    List<WidgetTypeInfoEntity> findByTenantAndImageUrl(@Param("tenantId") UUID tenantId, @Param("imageLink") String imageLink, @Param("lmt") int lmt);

    @Query(nativeQuery = true,
            value = "SELECT wti.* FROM widget_type_info_view wti " +
                    "INNER JOIN (SELECT id FROM widget_type WHERE image = :imageLink " +
                    "OR LOWER(descriptor) LIKE LOWER(CONCAT('%', :imageLink, '%')) LIMIT :lmt) wt " +
                    "ON wti.id = wt.id")
    List<WidgetTypeInfoEntity> findByImageUrl(@Param("imageLink") String imageLink, @Param("lmt") int lmt);

}
