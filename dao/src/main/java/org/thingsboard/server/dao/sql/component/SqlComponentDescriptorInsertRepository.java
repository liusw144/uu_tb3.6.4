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
package org.thingsboard.server.dao.sql.component;

import org.springframework.stereotype.Repository;
import org.thingsboard.server.dao.model.sql.ComponentDescriptorEntity;

@Repository
public class SqlComponentDescriptorInsertRepository extends AbstractComponentDescriptorInsertRepository {

    private static final String INSERT_OR_UPDATE =
            "INSERT INTO component_descriptor (id, created_time, actions, clazz, configuration_descriptor, configuration_version, name, scope, type, clustering_mode, has_queue_name) " +
                    "VALUES (:id, :created_time, :actions, :clazz, :configuration_descriptor, :configuration_version, :name, :scope, :type, :clustering_mode, :has_queue_name) " +
                    "ON DUPLICATE KEY UPDATE id = VALUES(id), created_time = VALUES(created_time), actions = VALUES(actions), " +
                    "clazz = VALUES(clazz), configuration_descriptor = VALUES(configuration_descriptor), " +
                    "configuration_version = VALUES(configuration_version), name = VALUES(name), scope = VALUES(scope), " +
                    "type = VALUES(type), clustering_mode = VALUES(clustering_mode), has_queue_name = VALUES(has_queue_name)";

    @Override
    public ComponentDescriptorEntity saveOrUpdate(ComponentDescriptorEntity entity) {
        return saveAndGet(entity, INSERT_OR_UPDATE, INSERT_OR_UPDATE);
    }

    @Override
    protected ComponentDescriptorEntity doProcessSaveOrUpdate(ComponentDescriptorEntity entity, String query) {
        getQuery(entity, query).executeUpdate();
        entityManager.clear();
        return entityManager.find(ComponentDescriptorEntity.class, entity.getUuid());
    }
}
