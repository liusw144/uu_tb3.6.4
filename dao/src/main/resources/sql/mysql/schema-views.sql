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

-- Pure MySQL views (zero stored functions; alarm atomic operations are handled
-- transactionally in Java via MySqlAlarmAtomicOperations).

CREATE OR REPLACE SQL SECURITY INVOKER VIEW device_info_active_attribute_view AS
SELECT d.*,
       c.title AS customer_title,
       CASE
           WHEN c.additional_info IS NOT NULL AND JSON_VALID(c.additional_info)
               THEN IF(LOWER(JSON_UNQUOTE(JSON_EXTRACT(c.additional_info, '$.isPublic'))) = 'true', 1, 0)
           ELSE 0
       END AS customer_is_public,
       d.type AS device_profile_name,
       COALESCE(da.bool_v, 0) AS active
FROM device d
         LEFT JOIN customer c ON c.id = d.customer_id
         LEFT JOIN attribute_kv da
                   ON da.entity_type = 'DEVICE'
                       AND da.entity_id = d.id
                       AND da.attribute_type = 'SERVER_SCOPE'
                       AND da.attribute_key = 'active';
-- STATEMENT --
CREATE OR REPLACE SQL SECURITY INVOKER VIEW device_info_active_ts_view AS
SELECT d.*,
       c.title AS customer_title,
       CASE
           WHEN c.additional_info IS NOT NULL AND JSON_VALID(c.additional_info)
               THEN IF(LOWER(JSON_UNQUOTE(JSON_EXTRACT(c.additional_info, '$.isPublic'))) = 'true', 1, 0)
           ELSE 0
       END AS customer_is_public,
       d.type AS device_profile_name,
       COALESCE(dt.bool_v, 0) AS active
FROM device d
         LEFT JOIN customer c ON c.id = d.customer_id
         LEFT JOIN ts_kv_latest dt
                   ON dt.entity_id = d.id
                       AND dt.`key` = (SELECT key_id FROM ts_kv_dictionary WHERE `key` = 'active');
-- STATEMENT --
CREATE OR REPLACE SQL SECURITY INVOKER VIEW device_info_view AS
SELECT * FROM device_info_active_attribute_view;
-- STATEMENT --
CREATE OR REPLACE SQL SECURITY INVOKER VIEW alarm_info AS
SELECT a.*,
       (CASE
            WHEN a.acknowledged = 1 AND a.cleared = 1 THEN 'CLEARED_ACK'
            WHEN a.acknowledged = 0 AND a.cleared = 1 THEN 'CLEARED_UNACK'
            WHEN a.acknowledged = 1 AND a.cleared = 0 THEN 'ACTIVE_ACK'
            WHEN a.acknowledged = 0 AND a.cleared = 0 THEN 'ACTIVE_UNACK'
           END) AS status,
       COALESCE(
               CASE
                   WHEN a.originator_type = 0 THEN (SELECT title FROM tenant WHERE id = a.originator_id)
                   WHEN a.originator_type = 1 THEN (SELECT title FROM customer WHERE id = a.originator_id)
                   WHEN a.originator_type = 2 THEN (SELECT email FROM tb_user WHERE id = a.originator_id)
                   WHEN a.originator_type = 3 THEN (SELECT title FROM dashboard WHERE id = a.originator_id)
                   WHEN a.originator_type = 4 THEN (SELECT name FROM asset WHERE id = a.originator_id)
                   WHEN a.originator_type = 5 THEN (SELECT name FROM device WHERE id = a.originator_id)
                   WHEN a.originator_type = 9 THEN (SELECT name FROM entity_view WHERE id = a.originator_id)
                   WHEN a.originator_type = 13 THEN (SELECT name FROM device_profile WHERE id = a.originator_id)
                   WHEN a.originator_type = 14 THEN (SELECT name FROM asset_profile WHERE id = a.originator_id)
                   WHEN a.originator_type = 18 THEN (SELECT name FROM edge WHERE id = a.originator_id)
                   END,
               'Deleted') AS originator_name,
       COALESCE(
               CASE
                   WHEN a.originator_type = 0 THEN (SELECT title FROM tenant WHERE id = a.originator_id)
                   WHEN a.originator_type = 1 THEN (SELECT COALESCE(NULLIF(title, ''), email) FROM customer WHERE id = a.originator_id)
                   WHEN a.originator_type = 2 THEN (SELECT email FROM tb_user WHERE id = a.originator_id)
                   WHEN a.originator_type = 3 THEN (SELECT title FROM dashboard WHERE id = a.originator_id)
                   WHEN a.originator_type = 4 THEN (SELECT COALESCE(NULLIF(label, ''), name) FROM asset WHERE id = a.originator_id)
                   WHEN a.originator_type = 5 THEN (SELECT COALESCE(NULLIF(label, ''), name) FROM device WHERE id = a.originator_id)
                   WHEN a.originator_type = 9 THEN (SELECT name FROM entity_view WHERE id = a.originator_id)
                   WHEN a.originator_type = 13 THEN (SELECT name FROM device_profile WHERE id = a.originator_id)
                   WHEN a.originator_type = 14 THEN (SELECT name FROM asset_profile WHERE id = a.originator_id)
                   WHEN a.originator_type = 18 THEN (SELECT COALESCE(NULLIF(label, ''), name) FROM edge WHERE id = a.originator_id)
                   END,
               'Deleted') AS originator_label,
       u.first_name AS assignee_first_name,
       u.last_name AS assignee_last_name,
       u.email AS assignee_email
FROM alarm a
         LEFT JOIN tb_user u ON u.id = a.assignee_id;
-- STATEMENT --
CREATE OR REPLACE SQL SECURITY INVOKER VIEW widget_type_info_view AS
SELECT t.*,
       CASE
           WHEN t.descriptor IS NOT NULL AND JSON_VALID(t.descriptor)
               THEN COALESCE(JSON_UNQUOTE(JSON_EXTRACT(t.descriptor, '$.type')), '')
           ELSE ''
       END AS widget_type
FROM widget_type t;
