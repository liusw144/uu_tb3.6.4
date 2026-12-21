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
package org.thingsboard.server.dao.mysql;

import lombok.extern.slf4j.Slf4j;
import org.junit.Assume;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.thingsboard.server.common.data.Device;
import org.thingsboard.server.common.data.alarm.AlarmApiCallResult;
import org.thingsboard.server.common.data.alarm.AlarmCreateOrUpdateActiveRequest;
import org.thingsboard.server.common.data.alarm.AlarmSeverity;
import org.thingsboard.server.common.data.id.AlarmId;
import org.thingsboard.server.common.data.id.UserId;
import org.thingsboard.server.dao.alarm.AlarmDao;
import org.thingsboard.server.dao.device.DeviceService;
import org.thingsboard.server.dao.model.sqlts.ts.TsKvEntity;
import org.thingsboard.server.dao.service.AbstractServiceTest;
import org.thingsboard.server.dao.service.DaoSqlTest;
import org.thingsboard.server.dao.sqlts.insert.InsertTsRepository;
import org.thingsboard.server.dao.sqlts.insert.sql.SqlPartitioningRepository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Production-readiness stress test for MySQL 5.7.44 / 8.0.46 / 8.4.8:
 * - Risk 2: High-concurrency alarm atomic operations (deadlock retry & single-active-alarm invariant)
 * - Risk 3: Million-row ts_kv bulk ingestion, EXPLAIN index audit, and concurrent batched TTL cleanup
 *
 * Opt-in via {@code -Dmysql.stress.enabled=true} or env {@code MYSQL_STRESS_ENABLED=true}.
 */
@Slf4j
@DaoSqlTest
public class MySqlProductionStressVerificationTest extends AbstractServiceTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DeviceService deviceService;

    @Autowired
    private AlarmDao alarmDao;

    @Autowired
    private InsertTsRepository<TsKvEntity> insertTsRepository;

    @Autowired
    private SqlPartitioningRepository partitioningRepository;

    private static boolean isStressEnabled() {
        String prop = System.getProperty("mysql.stress.enabled", System.getenv("MYSQL_STRESS_ENABLED"));
        return "true".equalsIgnoreCase(prop);
    }

    private void assumeMySqlStressMode() throws Exception {
        Assume.assumeTrue("Skipping MySQL production stress test (set -Dmysql.stress.enabled=true to run)",
                isStressEnabled());
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            Assume.assumeTrue("Skipping: active datasource is not MySQL (" + product + ")",
                    product != null && product.toLowerCase().contains("mysql"));
            log.info("=== MySQL Production Stress Target: {} {} ===",
                    product, conn.getMetaData().getDatabaseProductVersion());
        }
    }

    @Test
    public void testRisk2_HighConcurrencyAlarmDeadlockAndAtomicity() throws Exception {
        assumeMySqlStressMode();

        int threads = Integer.parseInt(System.getProperty("mysql.stress.alarm.threads",
                System.getenv().getOrDefault("MYSQL_STRESS_ALARM_THREADS", "32")));
        int opsPerThread = Integer.parseInt(System.getProperty("mysql.stress.alarm.ops",
                System.getenv().getOrDefault("MYSQL_STRESS_ALARM_OPS", "20")));

        Device device = new Device();
        device.setTenantId(tenantId);
        device.setName("Alarm-Stress-Device-" + UUID.randomUUID());
        device.setType("default");
        Device savedDevice = deviceService.saveDevice(device);

        String alarmType = "Stress High Temp";
        UserId assigneeId = new UserId(UUID.randomUUID());

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successOps = new AtomicInteger();
        AtomicInteger failedOps = new AtomicInteger();
        AtomicReference<AlarmId> latestAlarmId = new AtomicReference<>();
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

        long t0 = System.currentTimeMillis();
        List<Future<?>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final int workerId = t;
            futures.add(pool.submit(() -> {
                try {
                    startGate.await();
                    for (int i = 0; i < opsPerThread; i++) {
                        int action = (workerId + i) % 5;
                        long now = System.currentTimeMillis();
                        try {
                            if (action == 0 || action == 1) {
                                AlarmCreateOrUpdateActiveRequest req = AlarmCreateOrUpdateActiveRequest.builder()
                                        .tenantId(tenantId)
                                        .originator(savedDevice.getId())
                                        .type(alarmType)
                                        .severity(i % 2 == 0 ? AlarmSeverity.CRITICAL : AlarmSeverity.MAJOR)
                                        .startTs(now)
                                        .endTs(now)
                                        .build();
                                AlarmApiCallResult res = alarmDao.createOrUpdateActiveAlarm(req, true);
                                if (res.isSuccessful() && res.getAlarm() != null) {
                                    latestAlarmId.set(res.getAlarm().getId());
                                }
                            } else {
                                AlarmId id = latestAlarmId.get();
                                if (id != null) {
                                    if (action == 2) {
                                        alarmDao.acknowledgeAlarm(tenantId, id, now);
                                    } else if (action == 3) {
                                        alarmDao.assignAlarm(tenantId, id, assigneeId, now);
                                    } else {
                                        alarmDao.clearAlarm(tenantId, id, now, null);
                                    }
                                }
                            }
                            successOps.incrementAndGet();
                        } catch (Throwable ex) {
                            failedOps.incrementAndGet();
                            errors.add(ex);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        startGate.countDown();
        for (Future<?> f : futures) {
            f.get(120, TimeUnit.SECONDS);
        }
        pool.shutdown();
        pool.awaitTermination(30, TimeUnit.SECONDS);
        long elapsedMs = System.currentTimeMillis() - t0;

        Integer activeUnclearedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM alarm WHERE tenant_id = ? AND originator_id = ? AND type = ? AND cleared = false",
                Integer.class, tenantId.getId().toString(), savedDevice.getId().getId().toString(), alarmType);

        Integer alarmTypesCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM alarm_types WHERE tenant_id = ? AND type = ?",
                Integer.class, tenantId.getId().toString(), alarmType);

        log.info("=== Risk 2 Alarm Stress Result: threads={}, totalOps={}, success={}, failed={}, elapsedMs={}, activeUncleared={}, alarmTypes={} ===",
                threads, threads * opsPerThread, successOps.get(), failedOps.get(), elapsedMs, activeUnclearedCount, alarmTypesCount);

        assertThat(errors)
                .as("Zero uncaught exceptions or deadlock leaks allowed under concurrent alarm storm")
                .isEmpty();
        assertThat(activeUnclearedCount)
                .as("At most 1 active uncleared alarm may exist per (originator, type)")
                .isLessThanOrEqualTo(1);
        assertThat(alarmTypesCount).isEqualTo(1);
    }

    @Test
    public void testRisk3_MillionRowTsKvIngestionExplainAndConcurrentTtlCleanup() throws Exception {
        assumeMySqlStressMode();

        int totalRows = Integer.parseInt(System.getProperty("mysql.stress.ts.rows",
                System.getenv().getOrDefault("MYSQL_STRESS_TS_ROWS", "1000000")));
        int batchSize = 5000;
        int deviceCount = 100;
        int rowsPerDevice = totalRows / deviceCount;

        // Register a dictionary key
        jdbcTemplate.update("INSERT IGNORE INTO ts_kv_dictionary (`key`) VALUES (?)", "stress_temp");
        Integer keyId = jdbcTemplate.queryForObject(
                "SELECT key_id FROM ts_kv_dictionary WHERE `key` = ?", Integer.class, "stress_temp");
        assertThat(keyId).isNotNull();

        List<UUID> deviceIds = new ArrayList<>(deviceCount);
        for (int d = 0; d < deviceCount; d++) {
            deviceIds.add(UUID.randomUUID());
        }

        // Half rows expired (ts < cutoff), half rows active (ts >= cutoff)
        long baseTs = 1700000000000L;
        long cutoffTs = baseTs + (rowsPerDevice / 2L) * 1000L;

        // 1. Bulk ingestion benchmark
        long insertStart = System.currentTimeMillis();
        List<TsKvEntity> batch = new ArrayList<>(batchSize);
        int inserted = 0;
        for (int d = 0; d < deviceCount; d++) {
            UUID entityId = deviceIds.get(d);
            for (int r = 0; r < rowsPerDevice; r++) {
                TsKvEntity e = new TsKvEntity();
                e.setEntityId(entityId);
                e.setKey(keyId);
                e.setTs(baseTs + r * 1000L);
                e.setDoubleValue(20.0 + (r % 50) * 0.5);
                batch.add(e);
                if (batch.size() >= batchSize) {
                    insertTsRepository.saveOrUpdate(batch);
                    inserted += batch.size();
                    batch.clear();
                }
            }
        }
        if (!batch.isEmpty()) {
            insertTsRepository.saveOrUpdate(batch);
            inserted += batch.size();
            batch.clear();
        }
        long insertMs = Math.max(1, System.currentTimeMillis() - insertStart);
        long writeTps = (inserted * 1000L) / insertMs;
        log.info("=== Risk 3 Bulk Ingestion: inserted={} rows in {} ms (~{} rows/sec) ===",
                inserted, insertMs, writeTps);

        // 2. EXPLAIN index audit (verify NO full table scan on range query or TTL cleanup)
        List<Map<String, Object>> rangeExplain = jdbcTemplate.queryForList(
                "EXPLAIN SELECT AVG(dbl_v), COUNT(*) FROM ts_kv WHERE entity_id = ? AND `key` = ? AND ts >= ? AND ts < ?",
                deviceIds.get(0).toString(), keyId, cutoffTs, cutoffTs + 3600_000L);
        List<Map<String, Object>> ttlExplain = jdbcTemplate.queryForList(
                "EXPLAIN SELECT ts FROM ts_kv WHERE ts < ? LIMIT 10000", cutoffTs);

        log.info("=== Risk 3 EXPLAIN range query: {} ===", rangeExplain);
        log.info("=== Risk 3 EXPLAIN TTL scan: {} ===", ttlExplain);
        assertThat(String.valueOf(rangeExplain.get(0).get("type"))).isNotEqualToIgnoringCase("ALL");
        assertThat(String.valueOf(ttlExplain.get(0).get("type"))).isNotEqualToIgnoringCase("ALL");

        // 3. Concurrent queries while batched TTL cleanup (DELETE ... LIMIT 10000) runs
        ExecutorService queryPool = Executors.newFixedThreadPool(4);
        AtomicInteger concurrentQueriesOk = new AtomicInteger();
        AtomicReference<Throwable> queryError = new AtomicReference<>();
        volatileHolder running = new volatileHolder();

        List<Future<?>> queryFutures = new ArrayList<>();
        for (int q = 0; q < 4; q++) {
            final UUID targetDevice = deviceIds.get(q);
            queryFutures.add(queryPool.submit(() -> {
                while (running.active) {
                    try {
                        Double avg = jdbcTemplate.queryForObject(
                                "SELECT AVG(dbl_v) FROM ts_kv WHERE entity_id = ? AND `key` = ? AND ts >= ?",
                                Double.class, targetDevice.toString(), keyId, cutoffTs);
                        assertThat(avg).isNotNull();
                        concurrentQueriesOk.incrementAndGet();
                    } catch (Throwable ex) {
                        queryError.compareAndSet(null, ex);
                        break;
                    }
                }
            }));
        }

        long ttlStart = System.currentTimeMillis();
        partitioningRepository.dropPartitionsBefore("ts_kv", cutoffTs, 0L);
        long ttlMs = Math.max(1, System.currentTimeMillis() - ttlStart);
        running.active = false;

        for (Future<?> f : queryFutures) {
            f.get(30, TimeUnit.SECONDS);
        }
        queryPool.shutdown();
        queryPool.awaitTermination(15, TimeUnit.SECONDS);

        Long remainingExpired = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ts_kv WHERE `key` = ? AND ts < ?", Long.class, keyId, cutoffTs);
        Long remainingActive = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ts_kv WHERE `key` = ? AND ts >= ?", Long.class, keyId, cutoffTs);

        long expectedRemaining = inserted - (deviceCount * (rowsPerDevice / 2L));
        long deletedRows = inserted - expectedRemaining;
        long deleteRate = (deletedRows * 1000L) / ttlMs;
        log.info("=== Risk 3 TTL Cleanup: deleted={} rows in {} ms (~{} rows/sec), concurrentQueriesOk={}, remainingExpired={}, remainingActive={} ===",
                deletedRows, ttlMs, deleteRate, concurrentQueriesOk.get(), remainingExpired, remainingActive);

        assertThat(queryError.get()).isNull();
        assertThat(remainingExpired).isEqualTo(0L);
        assertThat(remainingActive).isEqualTo(expectedRemaining);

        // Cleanup synthetic stress rows so test DB stays tidy
        partitioningRepository.dropPartitionsBefore("ts_kv", Long.MAX_VALUE, 0L);
    }

    private static final class volatileHolder {
        volatile boolean active = true;
    }

}
