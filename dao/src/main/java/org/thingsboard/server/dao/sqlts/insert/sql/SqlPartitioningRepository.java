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
package org.thingsboard.server.dao.sqlts.insert.sql;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.server.dao.timeseries.SqlPartition;

@Repository
@Slf4j
public class SqlPartitioningRepository {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public void save(SqlPartition partition) {
        // Regular InnoDB tables do not require a physical partition to be created.
        // Keep this method for the DAO's in-memory partition-window bookkeeping.
        log.trace("MySQL partition window registered: {}", partition);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED) // executing non-transactionally, so that parent transaction is not aborted on partition save error
    public void createPartitionIfNotExists(String table, long entityTs, long partitionDurationMs) {
        // The MySQL 5.7/8.x schema deliberately uses regular InnoDB tables. Dynamic partitions are
        // incompatible with the primary-key and foreign-key layout of these tables.
    }

    public long dropPartitionsBefore(String table, long ts, long partitionDurationMs) {
        String timestampColumn = "ts_kv".equals(table) ? "ts" :
                ("audit_log".equals(table) || "alarm_comment".equals(table) || "notification".equals(table) || "edge_event".equals(table)
                        ? "created_time" : "ts");
        int deleted = jdbcTemplate.update("DELETE FROM " + table + " WHERE " + timestampColumn + " < ?", ts);
        if (deleted > 0) {
            log.info("[{}] Deleted {} expired rows before {}", table, deleted, ts);
        }
        return ts;
    }

    public void cleanupPartitionsCache(String table, long expTime, long partitionDurationMs) {
        // No local partition metadata is cached in the MySQL implementation.
    }

    public long calculatePartitionStartTime(long ts, long partitionDuration) {
        return ts - (ts % partitionDuration);
    }

}
