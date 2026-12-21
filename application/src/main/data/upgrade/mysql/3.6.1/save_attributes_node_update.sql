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

-- MySQL 5.7/8.x JSON migration for the save attributes rule node.
UPDATE rule_node SET
    configuration = JSON_SET(
        configuration,
        '$.notifyDevice', IF(JSON_UNQUOTE(JSON_EXTRACT(configuration, '$.notifyDevice')) = 'false',
            JSON_EXTRACT('false', '$'), JSON_EXTRACT('true', '$')),
        '$.sendAttributesUpdatedNotification', IF(JSON_UNQUOTE(JSON_EXTRACT(configuration, '$.sendAttributesUpdatedNotification')) = 'true',
            JSON_EXTRACT('true', '$'), JSON_EXTRACT('false', '$')),
        '$.updateAttributesOnlyOnValueChange', IF(JSON_UNQUOTE(JSON_EXTRACT(configuration, '$.updateAttributesOnlyOnValueChange')) = 'false',
            JSON_EXTRACT('false', '$'), JSON_EXTRACT('true', '$'))
    ),
    configuration_version = 2
WHERE type = 'org.thingsboard.rule.engine.telemetry.TbMsgAttributesNode'
  AND configuration_version = 1
  AND configuration IS NOT NULL
  AND JSON_VALID(configuration);
