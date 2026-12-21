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
package org.thingsboard.server.dao.mysql.attributes;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.thingsboard.server.dao.model.sql.AttributeKvCompositeKey;
import org.thingsboard.server.dao.model.sql.AttributeKvEntity;

import java.util.List;
import java.util.UUID;

public interface MySqlAttributeKvRepository extends JpaRepository<AttributeKvEntity, AttributeKvCompositeKey> {

    @Query(value = "SELECT DISTINCT ak.attribute_key FROM attribute_kv ak " +
            "INNER JOIN (SELECT id FROM device WHERE tenant_id = :tenantId AND device_profile_id = :deviceProfileId LIMIT 100) d " +
            "ON ak.entity_id = d.id WHERE ak.entity_type = 'DEVICE' ORDER BY ak.attribute_key", nativeQuery = true)
    List<String> findAllKeysByDeviceProfileId(@Param("tenantId") UUID tenantId, @Param("deviceProfileId") UUID deviceProfileId);

    @Query(value = "SELECT DISTINCT ak.attribute_key FROM attribute_kv ak " +
            "INNER JOIN (SELECT id FROM device WHERE tenant_id = :tenantId LIMIT 100) d " +
            "ON ak.entity_id = d.id WHERE ak.entity_type = 'DEVICE' ORDER BY ak.attribute_key", nativeQuery = true)
    List<String> findAllKeysByTenantId(@Param("tenantId") UUID tenantId);

}
