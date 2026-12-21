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

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.model.sqlts.latest.TsKvLatestEntity;
import org.thingsboard.server.dao.sqlts.latest.SearchTsKvLatestRepository;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlTsLatestAnyDao;

import java.util.List;
import java.util.UUID;

@SqlTsLatestAnyDao
@MySqlDao
@Repository
public class MySqlSearchTsKvLatestRepository extends SearchTsKvLatestRepository {

    private static final String MYSQL_FIND_ALL_BY_ENTITY_ID_QUERY =
            "SELECT ts_kv_latest.entity_id AS entityId, ts_kv_latest.`key` AS keyId, ts_kv_dictionary.`key` AS strKey, " +
                    "ts_kv_latest.str_v AS strValue, ts_kv_latest.bool_v AS boolValue, ts_kv_latest.long_v AS longValue, " +
                    "ts_kv_latest.dbl_v AS doubleValue, ts_kv_latest.json_v AS jsonValue, ts_kv_latest.ts AS ts " +
                    "FROM ts_kv_latest " +
                    "INNER JOIN ts_kv_dictionary ON ts_kv_latest.`key` = ts_kv_dictionary.key_id " +
                    "WHERE ts_kv_latest.entity_id = ?";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public List<TsKvLatestEntity> findAllByEntityId(UUID entityId) {
        return jdbcTemplate.query(MYSQL_FIND_ALL_BY_ENTITY_ID_QUERY, (rs, rowNum) -> {
            TsKvLatestEntity entity = new TsKvLatestEntity();
            entity.setEntityId(DaoUtil.toUuid(rs.getObject("entityId")));
            entity.setKey(rs.getInt("keyId"));
            entity.setStrKey(rs.getString("strKey"));
            entity.setStrValue(rs.getString("strValue"));
            Object boolObj = rs.getObject("boolValue");
            entity.setBooleanValue(boolObj != null ? DaoUtil.toBoolean(boolObj) : null);
            Object longObj = rs.getObject("longValue");
            entity.setLongValue(longObj != null ? ((Number) longObj).longValue() : null);
            Object dblObj = rs.getObject("doubleValue");
            entity.setDoubleValue(dblObj != null ? ((Number) dblObj).doubleValue() : null);
            entity.setJsonValue(rs.getString("jsonValue"));
            entity.setTs(rs.getLong("ts"));
            return entity;
        }, entityId.toString());
    }

}
