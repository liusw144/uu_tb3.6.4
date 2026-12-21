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
package org.thingsboard.server.dao.mysql.ts;

import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.server.dao.model.sqlts.ts.TsKvEntity;
import org.thingsboard.server.dao.sqlts.insert.AbstractInsertRepository;
import org.thingsboard.server.dao.sqlts.insert.InsertTsRepository;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlTsDao;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

@SqlTsDao
@MySqlDao
@Repository
@Transactional
public class MySqlInsertTsRepository extends AbstractInsertRepository implements InsertTsRepository<TsKvEntity> {

    private static final String INSERT_ON_DUPLICATE_KEY_UPDATE =
            "INSERT INTO ts_kv (entity_id, `key`, ts, bool_v, str_v, long_v, dbl_v, json_v) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE bool_v = ?, str_v = ?, long_v = ?, dbl_v = ?, json_v = ?";

    @Override
    public void saveOrUpdate(List<TsKvEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(INSERT_ON_DUPLICATE_KEY_UPDATE, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                TsKvEntity entity = entities.get(i);
                ps.setString(1, entity.getEntityId().toString());
                ps.setInt(2, entity.getKey());
                ps.setLong(3, entity.getTs());

                if (entity.getBooleanValue() != null) {
                    ps.setBoolean(4, entity.getBooleanValue());
                    ps.setBoolean(9, entity.getBooleanValue());
                } else {
                    ps.setNull(4, Types.BOOLEAN);
                    ps.setNull(9, Types.BOOLEAN);
                }

                String strVal = replaceNullChars(entity.getStrValue());
                ps.setString(5, strVal);
                ps.setString(10, strVal);

                if (entity.getLongValue() != null) {
                    ps.setLong(6, entity.getLongValue());
                    ps.setLong(11, entity.getLongValue());
                } else {
                    ps.setNull(6, Types.BIGINT);
                    ps.setNull(11, Types.BIGINT);
                }

                if (entity.getDoubleValue() != null) {
                    ps.setDouble(7, entity.getDoubleValue());
                    ps.setDouble(12, entity.getDoubleValue());
                } else {
                    ps.setNull(7, Types.DOUBLE);
                    ps.setNull(12, Types.DOUBLE);
                }

                String jsonVal = replaceNullChars(entity.getJsonValue());
                if (jsonVal != null) {
                    ps.setString(8, jsonVal);
                    ps.setString(13, jsonVal);
                } else {
                    ps.setNull(8, Types.VARCHAR);
                    ps.setNull(13, Types.VARCHAR);
                }
            }

            @Override
            public int getBatchSize() {
                return entities.size();
            }
        });
    }

}
