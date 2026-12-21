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

import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.thingsboard.server.common.data.id.EntityId;
import org.thingsboard.server.common.data.id.TenantId;
import org.thingsboard.server.common.data.kv.Aggregation;
import org.thingsboard.server.common.data.kv.ReadTsKvQuery;
import org.thingsboard.server.common.data.kv.ReadTsKvQueryResult;
import org.thingsboard.server.common.data.kv.TsKvEntry;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.model.sqlts.ts.TsKvEntity;
import org.thingsboard.server.dao.sqlts.AbstractChunkedAggregationTimeseriesDao;
import org.thingsboard.server.dao.sqlts.insert.sql.SqlPartitioningRepository;
import org.thingsboard.server.dao.timeseries.SqlPartition;
import org.thingsboard.server.dao.util.MySqlDao;
import org.thingsboard.server.dao.util.SqlTsDao;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
@SqlTsDao
@MySqlDao
public class MySqlSqlTimeseriesDao extends AbstractChunkedAggregationTimeseriesDao {

    @Autowired
    private MySqlTsKvRepository mySqlTsKvRepository;

    @Autowired
    private SqlPartitioningRepository partitioningRepository;

    @Override
    public ListenableFuture<Integer> save(TenantId tenantId, EntityId entityId, TsKvEntry tsKvEntry, long ttl) {
        int dataPointDays = getDataPointDays(tsKvEntry, computeTtl(ttl));
        String strKey = tsKvEntry.getKey();
        Integer keyId = getOrSaveKeyId(strKey);
        TsKvEntity entity = new TsKvEntity();
        entity.setEntityId(entityId.getId());
        entity.setTs(tsKvEntry.getTs());
        entity.setKey(keyId);
        entity.setStrValue(tsKvEntry.getStrValue().orElse(null));
        entity.setDoubleValue(tsKvEntry.getDoubleValue().orElse(null));
        entity.setLongValue(tsKvEntry.getLongValue().orElse(null));
        entity.setBooleanValue(tsKvEntry.getBooleanValue().orElse(null));
        entity.setJsonValue(tsKvEntry.getJsonValue().orElse(null));
        return Futures.transform(tsQueue.add(entity), v -> dataPointDays, MoreExecutors.directExecutor());
    }

    @Override
    public ListenableFuture<ReadTsKvQueryResult> findAllAsync(TenantId tenantId, EntityId entityId, ReadTsKvQuery query) {
        if (Aggregation.NONE.equals(query.getAggParameters().getAggregation())) {
            Integer keyId = getOrSaveKeyId(query.getKey());
            List<TsKvEntity> tsKvEntities = mySqlTsKvRepository.findAllWithLimit(
                    entityId.getId(),
                    keyId,
                    query.getStartTs(),
                    query.getEndTs(),
                    PageRequest.ofSize(query.getLimit()).withSort(Sort.Direction.fromString(query.getOrder()), "ts"));
            tsKvEntities.forEach(tsKvEntity -> tsKvEntity.setStrKey(query.getKey()));
            List<TsKvEntry> tsKvEntries = DaoUtil.convertDataList(tsKvEntities);
            long lastTs = tsKvEntries.stream().map(TsKvEntry::getTs).max(Long::compare).orElse(query.getStartTs());
            return Futures.immediateFuture(new ReadTsKvQueryResult(query.getId(), tsKvEntries, lastTs));
        }
        return super.findAllAsync(tenantId, entityId, query);
    }

    @Override
    public void cleanup(long systemTtl) {
        if (systemTtl > 0) {
            long cutoffTs = System.currentTimeMillis() - TimeUnit.SECONDS.toMillis(systemTtl);
            log.info("Cleaning up MySQL ts_kv rows older than {} (systemTtl={}s)", cutoffTs, systemTtl);
            partitioningRepository.dropPartitionsBefore(SqlPartition.TS_KV, cutoffTs, 0);
        }
    }

}
