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
package org.thingsboard.server.dao.mysql.event;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.server.dao.model.sql.RuleChainDebugEventEntity;

import java.util.UUID;

public interface MySqlRuleChainDebugEventRepository extends JpaRepository<RuleChainDebugEventEntity, UUID> {

    @Query(nativeQuery = true,
            value = "SELECT * FROM rule_chain_debug_event e WHERE " +
                    "e.tenant_id = :tenantId AND e.entity_id = :entityId " +
                    "AND (:startTime IS NULL OR e.ts >= :startTime) " +
                    "AND (:endTime IS NULL OR e.ts <= :endTime) " +
                    "AND (:serviceId IS NULL OR LOWER(e.service_id) LIKE LOWER(CONCAT('%', :serviceId, '%'))) " +
                    "AND (:message IS NULL OR LOWER(e.e_message) LIKE LOWER(CONCAT('%', :message, '%'))) " +
                    "AND ((:isError = FALSE) OR e.e_error IS NOT NULL) " +
                    "AND (:error IS NULL OR LOWER(e.e_error) LIKE LOWER(CONCAT('%', :error, '%')))",
            countQuery = "SELECT COUNT(*) FROM rule_chain_debug_event e WHERE " +
                    "e.tenant_id = :tenantId AND e.entity_id = :entityId " +
                    "AND (:startTime IS NULL OR e.ts >= :startTime) " +
                    "AND (:endTime IS NULL OR e.ts <= :endTime) " +
                    "AND (:serviceId IS NULL OR LOWER(e.service_id) LIKE LOWER(CONCAT('%', :serviceId, '%'))) " +
                    "AND (:message IS NULL OR LOWER(e.e_message) LIKE LOWER(CONCAT('%', :message, '%'))) " +
                    "AND ((:isError = FALSE) OR e.e_error IS NOT NULL) " +
                    "AND (:error IS NULL OR LOWER(e.e_error) LIKE LOWER(CONCAT('%', :error, '%')))")
    Page<RuleChainDebugEventEntity> findEvents(@Param("tenantId") UUID tenantId,
                                               @Param("entityId") UUID entityId,
                                               @Param("startTime") Long startTime,
                                               @Param("endTime") Long endTime,
                                               @Param("serviceId") String server,
                                               @Param("message") String message,
                                               @Param("isError") boolean isError,
                                               @Param("error") String error,
                                               Pageable pageable);

    @Transactional
    @Modifying
    @Query(nativeQuery = true,
            value = "DELETE FROM rule_chain_debug_event WHERE " +
                    "tenant_id = :tenantId AND entity_id = :entityId " +
                    "AND (:startTime IS NULL OR ts >= :startTime) " +
                    "AND (:endTime IS NULL OR ts <= :endTime) " +
                    "AND (:serviceId IS NULL OR LOWER(service_id) LIKE LOWER(CONCAT('%', :serviceId, '%'))) " +
                    "AND (:message IS NULL OR LOWER(e_message) LIKE LOWER(CONCAT('%', :message, '%'))) " +
                    "AND ((:isError = FALSE) OR e_error IS NOT NULL) " +
                    "AND (:error IS NULL OR LOWER(e_error) LIKE LOWER(CONCAT('%', :error, '%')))")
    void removeEvents(@Param("tenantId") UUID tenantId,
                      @Param("entityId") UUID entityId,
                      @Param("startTime") Long startTime,
                      @Param("endTime") Long endTime,
                      @Param("serviceId") String server,
                      @Param("message") String message,
                      @Param("isError") boolean isError,
                      @Param("error") String error);

}
