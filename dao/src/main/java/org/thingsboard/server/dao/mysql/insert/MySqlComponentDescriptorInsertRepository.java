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
package org.thingsboard.server.dao.mysql.insert;

import org.springframework.stereotype.Repository;
import org.thingsboard.server.dao.model.sql.ComponentDescriptorEntity;
import org.thingsboard.server.dao.sql.component.AbstractComponentDescriptorInsertRepository;
import org.thingsboard.server.dao.util.MySqlDao;

import javax.persistence.Query;

@Repository
@MySqlDao
public class MySqlComponentDescriptorInsertRepository extends AbstractComponentDescriptorInsertRepository {

    private static final String INSERT_OR_UPDATE =
            "INSERT INTO component_descriptor (id, created_time, actions, clazz, configuration_descriptor, " +
                    "configuration_version, name, scope, type, clustering_mode, has_queue_name) " +
                    "VALUES (:id, :created_time, :actions, :clazz, :configuration_descriptor, " +
                    ":configuration_version, :name, :scope, :type, :clustering_mode, :has_queue_name) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "actions = :actions, created_time = :created_time, configuration_descriptor = :configuration_descriptor, " +
                    "configuration_version = :configuration_version, name = :name, scope = :scope, type = :type, " +
                    "clustering_mode = :clustering_mode, has_queue_name = :has_queue_name";

    private static final String SELECT_BY_CLAZZ =
            "SELECT * FROM component_descriptor WHERE clazz = :clazz";

    @Override
    public ComponentDescriptorEntity saveOrUpdate(ComponentDescriptorEntity entity) {
        return saveAndGet(entity, INSERT_OR_UPDATE, INSERT_OR_UPDATE);
    }

    @Override
    protected ComponentDescriptorEntity doProcessSaveOrUpdate(ComponentDescriptorEntity entity, String query) {
        Query upsert = entityManager.createNativeQuery(query)
                .setParameter("id", entity.getUuid().toString())
                .setParameter("created_time", entity.getCreatedTime())
                .setParameter("actions", entity.getActions())
                .setParameter("clazz", entity.getClazz())
                .setParameter("configuration_descriptor", entity.getConfigurationDescriptor().toString())
                .setParameter("configuration_version", entity.getConfigurationVersion())
                .setParameter("name", entity.getName())
                .setParameter("scope", entity.getScope().name())
                .setParameter("type", entity.getType().name())
                .setParameter("clustering_mode", entity.getClusteringMode().name())
                .setParameter("has_queue_name", entity.isHasQueueName());
        upsert.executeUpdate();
        return (ComponentDescriptorEntity) entityManager
                .createNativeQuery(SELECT_BY_CLAZZ, ComponentDescriptorEntity.class)
                .setParameter("clazz", entity.getClazz())
                .getSingleResult();
    }

}
