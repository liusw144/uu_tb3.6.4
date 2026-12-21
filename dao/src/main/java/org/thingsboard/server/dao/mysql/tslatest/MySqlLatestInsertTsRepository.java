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
package org.thingsboard.server.dao.mysql.tslatest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import org.thingsboard.server.dao.model.sqlts.latest.TsKvLatestEntity;
import org.thingsboard.server.dao.sqlts.insert.AbstractInsertRepository;
import org.thingsboard.server.dao.sqlts.insert.latest.InsertLatestTsRepository;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;
import org.thingsboard.server.dao.util.SqlTsLatestAnyDao;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

@SqlTsLatestAnyDao
@Repository
@Transactional
@SqlDao
@MySqlDao
public class MySqlLatestInsertTsRepository extends AbstractInsertRepository implements InsertLatestTsRepository {

    @Value("${sql.ts_latest.update_by_latest_ts:true}")
    private Boolean updateByLatestTs;

    private static final String INSERT_OR_UPDATE =
            "INSERT INTO ts_kv_latest (entity_id, `key`, ts, bool_v, str_v, long_v, dbl_v, json_v) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE bool_v = ?, str_v = ?, long_v = ?, dbl_v = ?, json_v = ?, ts = ?";

    /**
     * Evaluates ts <= ? against the existing row BEFORE updating ts (last column in SET),
     * avoiding deprecated VALUES() syntax in MySQL 8.0.20+/8.4 while remaining 100% compatible with 5.7.
     */
    private static final String INSERT_OR_UPDATE_BY_LATEST_TS =
            "INSERT INTO ts_kv_latest (entity_id, `key`, ts, bool_v, str_v, long_v, dbl_v, json_v) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "bool_v = IF(ts <= ?, ?, bool_v), " +
                    "str_v = IF(ts <= ?, ?, str_v), " +
                    "long_v = IF(ts <= ?, ?, long_v), " +
                    "dbl_v = IF(ts <= ?, ?, dbl_v), " +
                    "json_v = IF(ts <= ?, ?, json_v), " +
                    "ts = IF(ts <= ?, ?, ts)";

    @Override
    public void saveOrUpdate(List<TsKvLatestEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        transactionTemplate.execute(new TransactionCallbackWithoutResult() {
            @Override
            protected void doInTransactionWithoutResult(TransactionStatus status) {
                if (Boolean.TRUE.equals(updateByLatestTs)) {
                    jdbcTemplate.batchUpdate(INSERT_OR_UPDATE_BY_LATEST_TS, new BatchPreparedStatementSetter() {
                        @Override
                        public void setValues(PreparedStatement ps, int i) throws SQLException {
                            TsKvLatestEntity e = entities.get(i);
                            long ts = e.getTs();
                            ps.setString(1, e.getEntityId().toString());
                            ps.setInt(2, e.getKey());
                            ps.setLong(3, ts);

                            if (e.getBooleanValue() != null) {
                                ps.setBoolean(4, e.getBooleanValue());
                            } else {
                                ps.setNull(4, Types.BOOLEAN);
                            }

                            String strVal = replaceNullChars(e.getStrValue());
                            ps.setString(5, strVal);

                            if (e.getLongValue() != null) {
                                ps.setLong(6, e.getLongValue());
                            } else {
                                ps.setNull(6, Types.BIGINT);
                            }

                            if (e.getDoubleValue() != null) {
                                ps.setDouble(7, e.getDoubleValue());
                            } else {
                                ps.setNull(7, Types.DOUBLE);
                            }

                            String jsonVal = replaceNullChars(e.getJsonValue());
                            if (jsonVal != null) {
                                ps.setString(8, jsonVal);
                            } else {
                                ps.setNull(8, Types.VARCHAR);
                            }

                            ps.setLong(9, ts);
                            if (e.getBooleanValue() != null) {
                                ps.setBoolean(10, e.getBooleanValue());
                            } else {
                                ps.setNull(10, Types.BOOLEAN);
                            }

                            ps.setLong(11, ts);
                            ps.setString(12, strVal);

                            ps.setLong(13, ts);
                            if (e.getLongValue() != null) {
                                ps.setLong(14, e.getLongValue());
                            } else {
                                ps.setNull(14, Types.BIGINT);
                            }

                            ps.setLong(15, ts);
                            if (e.getDoubleValue() != null) {
                                ps.setDouble(16, e.getDoubleValue());
                            } else {
                                ps.setNull(16, Types.DOUBLE);
                            }

                            ps.setLong(17, ts);
                            if (jsonVal != null) {
                                ps.setString(18, jsonVal);
                            } else {
                                ps.setNull(18, Types.VARCHAR);
                            }

                            ps.setLong(19, ts);
                            ps.setLong(20, ts);
                        }

                        @Override
                        public int getBatchSize() {
                            return entities.size();
                        }
                    });
                } else {
                    jdbcTemplate.batchUpdate(INSERT_OR_UPDATE, new BatchPreparedStatementSetter() {
                        @Override
                        public void setValues(PreparedStatement ps, int i) throws SQLException {
                            TsKvLatestEntity e = entities.get(i);
                            ps.setString(1, e.getEntityId().toString());
                            ps.setInt(2, e.getKey());
                            ps.setLong(3, e.getTs());
                            ps.setLong(14, e.getTs());

                            if (e.getBooleanValue() != null) {
                                ps.setBoolean(4, e.getBooleanValue());
                                ps.setBoolean(9, e.getBooleanValue());
                            } else {
                                ps.setNull(4, Types.BOOLEAN);
                                ps.setNull(9, Types.BOOLEAN);
                            }

                            String strVal = replaceNullChars(e.getStrValue());
                            ps.setString(5, strVal);
                            ps.setString(10, strVal);

                            if (e.getLongValue() != null) {
                                ps.setLong(6, e.getLongValue());
                                ps.setLong(11, e.getLongValue());
                            } else {
                                ps.setNull(6, Types.BIGINT);
                                ps.setNull(11, Types.BIGINT);
                            }

                            if (e.getDoubleValue() != null) {
                                ps.setDouble(7, e.getDoubleValue());
                                ps.setDouble(12, e.getDoubleValue());
                            } else {
                                ps.setNull(7, Types.DOUBLE);
                                ps.setNull(12, Types.DOUBLE);
                            }

                            String jsonVal = replaceNullChars(e.getJsonValue());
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
        });
    }

}
