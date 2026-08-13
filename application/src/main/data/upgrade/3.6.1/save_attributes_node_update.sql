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
WHERE type = 'org.thingsboard.rule.engine.telemetry.TbMsgAttributesNode' AND configuration_version = 1
