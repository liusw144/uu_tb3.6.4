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

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.common.util.JacksonUtil;
import org.thingsboard.server.dao.model.sql.RelationEntity;
import org.thingsboard.server.dao.sql.relation.RelationInsertRepository;
import org.thingsboard.server.dao.util.MySqlDao;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

@Repository
@Transactional
@MySqlDao
public class MySqlRelationInsertRepository implements RelationInsertRepository {

    private static final String INSERT_ON_DUPLICATE_KEY_UPDATE_JPA =
            "INSERT INTO relation (from_id, from_type, to_id, to_type, relation_type_group, relation_type, additional_info) " +
                    "VALUES (:fromId, :fromType, :toId, :toType, :relationTypeGroup, :relationType, :additionalInfo) " +
                    "ON DUPLICATE KEY UPDATE additional_info = :additionalInfo";

    private static final String SELECT_RELATION_JPA =
            "SELECT * FROM relation WHERE from_id = :fromId AND from_type = :fromType AND to_id = :toId " +
                    "AND to_type = :toType AND relation_type_group = :relationTypeGroup AND relation_type = :relationType";

    private static final String INSERT_ON_DUPLICATE_KEY_UPDATE_JDBC =
            "INSERT INTO relation (from_id, from_type, to_id, to_type, relation_type_group, relation_type, additional_info) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE additional_info = ?";

    @PersistenceContext
    protected EntityManager entityManager;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Override
    public RelationEntity saveOrUpdate(RelationEntity entity) {
        String additionalInfo = entity.getAdditionalInfo() == null ? null : JacksonUtil.toString(entity.getAdditionalInfo());
        Query upsert = entityManager.createNativeQuery(INSERT_ON_DUPLICATE_KEY_UPDATE_JPA)
                .setParameter("fromId", entity.getFromId().toString())
                .setParameter("fromType", entity.getFromType())
                .setParameter("toId", entity.getToId().toString())
                .setParameter("toType", entity.getToType())
                .setParameter("relationTypeGroup", entity.getRelationTypeGroup())
                .setParameter("relationType", entity.getRelationType())
                .setParameter("additionalInfo", additionalInfo);
        upsert.executeUpdate();
        return (RelationEntity) entityManager.createNativeQuery(SELECT_RELATION_JPA, RelationEntity.class)
                .setParameter("fromId", entity.getFromId().toString())
                .setParameter("fromType", entity.getFromType())
                .setParameter("toId", entity.getToId().toString())
                .setParameter("toType", entity.getToType())
                .setParameter("relationTypeGroup", entity.getRelationTypeGroup())
                .setParameter("relationType", entity.getRelationType())
                .getSingleResult();
    }

    @Override
    public void saveOrUpdate(List<RelationEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(INSERT_ON_DUPLICATE_KEY_UPDATE_JDBC, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                RelationEntity relation = entities.get(i);
                ps.setString(1, relation.getFromId().toString());
                ps.setString(2, relation.getFromType());
                ps.setString(3, relation.getToId().toString());
                ps.setString(4, relation.getToType());
                ps.setString(5, relation.getRelationTypeGroup());
                ps.setString(6, relation.getRelationType());
                String json = relation.getAdditionalInfo() == null ? null : JacksonUtil.toString(relation.getAdditionalInfo());
                ps.setString(7, json);
                ps.setString(8, json);
            }

            @Override
            public int getBatchSize() {
                return entities.size();
            }
        });
    }

}
