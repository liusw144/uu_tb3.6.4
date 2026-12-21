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

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.thingsboard.server.dao.model.sql.AttributeKvEntity;
import org.thingsboard.server.dao.sql.attributes.AttributeKvInsertRepository;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlDao;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.regex.Pattern;

@Repository
@Slf4j
@SqlDao
@MySqlDao
public class MySqlAttributesInsertRepository extends AttributeKvInsertRepository {

    private static final ThreadLocal<Pattern> PATTERN_THREAD_LOCAL =
            ThreadLocal.withInitial(() -> Pattern.compile(String.valueOf(Character.MIN_VALUE)));
    private static final String EMPTY_STR = "";

    private static final String INSERT_OR_UPDATE =
            "INSERT INTO attribute_kv (entity_type, entity_id, attribute_type, attribute_key, str_v, long_v, dbl_v, bool_v, json_v, last_update_ts) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON), ?) " +
                    "ON DUPLICATE KEY UPDATE str_v = ?, long_v = ?, dbl_v = ?, bool_v = ?, json_v = CAST(? AS JSON), last_update_ts = ?";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Value("${sql.remove_null_chars:true}")
    private boolean removeNullChars;

    @Override
    public void saveOrUpdate(List<AttributeKvEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        transactionTemplate.execute(new TransactionCallbackWithoutResult() {
            @Override
            protected void doInTransactionWithoutResult(TransactionStatus status) {
                jdbcTemplate.batchUpdate(INSERT_OR_UPDATE, new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        AttributeKvEntity kv = entities.get(i);
                        ps.setString(1, kv.getId().getEntityType().name());
                        ps.setString(2, kv.getId().getEntityId().toString());
                        ps.setString(3, kv.getId().getAttributeType());
                        ps.setString(4, kv.getId().getAttributeKey());

                        String strVal = replaceNullChars(kv.getStrValue());
                        ps.setString(5, strVal);
                        ps.setString(11, strVal);

                        if (kv.getLongValue() != null) {
                            ps.setLong(6, kv.getLongValue());
                            ps.setLong(12, kv.getLongValue());
                        } else {
                            ps.setNull(6, Types.BIGINT);
                            ps.setNull(12, Types.BIGINT);
                        }

                        if (kv.getDoubleValue() != null) {
                            ps.setDouble(7, kv.getDoubleValue());
                            ps.setDouble(13, kv.getDoubleValue());
                        } else {
                            ps.setNull(7, Types.DOUBLE);
                            ps.setNull(13, Types.DOUBLE);
                        }

                        if (kv.getBooleanValue() != null) {
                            ps.setBoolean(8, kv.getBooleanValue());
                            ps.setBoolean(14, kv.getBooleanValue());
                        } else {
                            ps.setNull(8, Types.BOOLEAN);
                            ps.setNull(14, Types.BOOLEAN);
                        }

                        String jsonVal = replaceNullChars(kv.getJsonValue());
                        if (jsonVal != null) {
                            ps.setString(9, jsonVal);
                            ps.setString(15, jsonVal);
                        } else {
                            ps.setNull(9, Types.VARCHAR);
                            ps.setNull(15, Types.VARCHAR);
                        }

                        ps.setLong(10, kv.getLastUpdateTs());
                        ps.setLong(16, kv.getLastUpdateTs());
                    }

                    @Override
                    public int getBatchSize() {
                        return entities.size();
                    }
                });
            }
        });
    }

    private String replaceNullChars(String strValue) {
        if (removeNullChars && strValue != null) {
            return PATTERN_THREAD_LOCAL.get().matcher(strValue).replaceAll(EMPTY_STR);
        }
        return strValue;
    }

}
