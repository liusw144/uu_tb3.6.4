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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.thingsboard.server.dao.sqlts.insert.sql.SqlPartitioningRepository;
import org.thingsboard.server.dao.timeseries.SqlPartition;
import org.thingsboard.server.dao.util.MySqlDao;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Repository
@Slf4j
@MySqlDao
public class MySqlPartitioningRepository extends SqlPartitioningRepository {

    private static final int DELETE_BATCH_SIZE = 10000;

    private static final Map<String, String> TABLE_TIME_COLUMN = Map.of(
            "ts_kv", "ts",
            "rule_node_debug_event", "ts",
            "rule_chain_debug_event", "ts",
            "stats_event", "ts",
            "lc_event", "ts",
            "error_event", "ts",
            "edge_event", "ts",
            "audit_log", "created_time",
            "alarm_comment", "created_time",
            "notification", "created_time"
    );

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public void save(SqlPartition partition) {
        // MySQL tables are non-partitioned; no-op.
    }

    @Override
    public void createPartitionIfNotExists(String table, long entityTs, long partitionDurationMs) {
        // MySQL tables are non-partitioned; no-op.
    }

    @Override
    public long dropPartitionsBefore(String table, long ts, long partitionDurationMs) {
        String timeColumn = TABLE_TIME_COLUMN.get(table);
        if (timeColumn == null) {
            log.warn("Skipping MySQL TTL cleanup for unrecognized table [{}]", table);
            return -1;
        }
        String sql = "DELETE FROM " + table + " WHERE " + timeColumn + " < ? LIMIT " + DELETE_BATCH_SIZE;
        long totalDeleted = 0;
        int deleted;
        do {
            deleted = jdbcTemplate.update(sql, ts);
            totalDeleted += deleted;
        } while (deleted >= DELETE_BATCH_SIZE);
        log.debug("[{}] Deleted {} expired rows (where {} < {}) in MySQL batches", table, totalDeleted, timeColumn, ts);
        return totalDeleted > 0 ? ts : -1;
    }

    @Override
    public void cleanupPartitionsCache(String table, long expTime, long partitionDurationMs) {
        // No-op on MySQL
    }

    @Override
    public List<Long> fetchPartitions(String table) {
        return Collections.emptyList();
    }

}
