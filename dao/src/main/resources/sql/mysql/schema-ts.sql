--
-- Copyright © 2016-2024 The Thingsboard Authors
--
-- Licensed under the Apache License, Version 2.0 (the "License");
-- you may not use this file except in compliance with the License.
-- You may obtain a copy of the License at
--
--     http://www.apache.org/licenses/LICENSE-2.0
--
-- Unless required by applicable law or agreed to in writing, software
-- distributed under the License is distributed on an "AS IS" BASIS,
-- WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
-- See the License for the specific language governing permissions and
-- limitations under the License.
--

CREATE TABLE IF NOT EXISTS ts_kv_dictionary (
    `key` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    key_id INT NOT NULL AUTO_INCREMENT,
    PRIMARY KEY (`key`),
    CONSTRAINT ts_kv_dictionary_key_id_unq UNIQUE (key_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
-- STATEMENT --
CREATE TABLE IF NOT EXISTS ts_kv_latest (
    entity_id VARCHAR(36) NOT NULL,
    `key` INT NOT NULL,
    ts BIGINT NOT NULL,
    bool_v TINYINT(1),
    str_v LONGTEXT,
    long_v BIGINT,
    dbl_v DOUBLE,
    json_v LONGTEXT,
    PRIMARY KEY (entity_id, `key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
-- STATEMENT --
CREATE TABLE IF NOT EXISTS ts_kv (
    entity_id VARCHAR(36) NOT NULL,
    `key` INT NOT NULL,
    ts BIGINT NOT NULL,
    bool_v TINYINT(1),
    str_v LONGTEXT,
    long_v BIGINT,
    dbl_v DOUBLE,
    json_v LONGTEXT,
    PRIMARY KEY (entity_id, `key`, ts),
    INDEX idx_ts_kv_ts (ts)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
