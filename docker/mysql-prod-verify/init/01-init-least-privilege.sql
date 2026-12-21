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

-- Least-privilege application account for production verification:
-- Deliberately omits SUPER, SYSTEM_VARIABLES_ADMIN, CREATE ROUTINE, ALTER ROUTINE, TRIGGER.
CREATE DATABASE IF NOT EXISTS `thingsboard`
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'tb_app'@'%' IDENTIFIED BY 'tb_app_pass';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, DROP, INDEX, ALTER, CREATE VIEW, SHOW VIEW, REFERENCES
    ON `thingsboard`.* TO 'tb_app'@'%';
FLUSH PRIVILEGES;
