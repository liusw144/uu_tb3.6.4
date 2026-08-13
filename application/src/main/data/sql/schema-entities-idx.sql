CREATE INDEX idx_alarm_originator_alarm_type ON alarm(originator_id, type, start_ts)
-- STATEMENT --
CREATE INDEX idx_alarm_originator_created_time ON alarm(originator_id, created_time)
-- STATEMENT --
CREATE INDEX idx_alarm_tenant_created_time ON alarm(tenant_id, created_time)
-- STATEMENT --
CREATE INDEX idx_alarm_tenant_alarm_type_created_time ON alarm(tenant_id, type, created_time)
-- STATEMENT --
CREATE INDEX idx_alarm_tenant_assignee_created_time ON alarm(tenant_id, assignee_id, created_time)
-- STATEMENT --
CREATE INDEX idx_entity_alarm_created_time ON entity_alarm(tenant_id, entity_id, created_time)
-- STATEMENT --
CREATE INDEX idx_entity_alarm_alarm_id ON entity_alarm(alarm_id)
-- STATEMENT --
CREATE INDEX idx_relation_to_id ON relation(relation_type_group, to_type, to_id)
-- STATEMENT --
CREATE INDEX idx_relation_from_id ON relation(relation_type_group, from_type, from_id)
-- STATEMENT --
CREATE INDEX idx_device_customer_id ON device(tenant_id, customer_id)
-- STATEMENT --
CREATE INDEX idx_device_customer_id_and_type ON device(tenant_id, customer_id, type)
-- STATEMENT --
CREATE INDEX idx_device_type ON device(tenant_id, type)
-- STATEMENT --
CREATE INDEX idx_device_device_profile_id ON device(tenant_id, device_profile_id)
-- STATEMENT --
CREATE INDEX idx_asset_customer_id ON asset(tenant_id, customer_id)
-- STATEMENT --
CREATE INDEX idx_asset_customer_id_and_type ON asset(tenant_id, customer_id, type)
-- STATEMENT --
CREATE INDEX idx_asset_type ON asset(tenant_id, type)
-- STATEMENT --
CREATE INDEX idx_asset_profile_id ON asset(tenant_id, asset_profile_id)
-- STATEMENT --
CREATE INDEX idx_attribute_kv_by_key_and_last_update_ts ON attribute_kv(entity_id, attribute_key, last_update_ts)
-- STATEMENT --
CREATE INDEX idx_audit_log_tenant_id_and_created_time ON audit_log(tenant_id, created_time)
-- STATEMENT --
CREATE INDEX idx_audit_log_id ON audit_log(id)
-- STATEMENT --
CREATE INDEX idx_edge_event_tenant_id_and_created_time ON edge_event(tenant_id, created_time)
-- STATEMENT --
CREATE INDEX idx_edge_event_tenant_id_edge_id_created_time ON edge_event(tenant_id, edge_id, created_time)
-- STATEMENT --
CREATE UNIQUE INDEX idx_edge_event_id ON edge_event(id)
-- STATEMENT --
CREATE INDEX idx_rpc_tenant_id_device_id ON rpc(tenant_id, device_id)
-- STATEMENT --
CREATE INDEX idx_rule_node_type_id_configuration_version ON rule_node(type, id, configuration_version)
-- STATEMENT --
CREATE INDEX idx_api_usage_state_entity_id ON api_usage_state(entity_id)
-- STATEMENT --
CREATE INDEX idx_alarm_comment_alarm_id ON alarm_comment(alarm_id)
-- STATEMENT --
CREATE INDEX idx_notification_target_tenant_id_created_time ON notification_target(tenant_id, created_time)
-- STATEMENT --
CREATE INDEX idx_notification_template_tenant_id_created_time ON notification_template(tenant_id, created_time)
-- STATEMENT --
CREATE INDEX idx_notification_rule_tenant_id_trigger_type_created_time ON notification_rule(tenant_id, trigger_type, created_time)
-- STATEMENT --
CREATE INDEX idx_notification_request_tenant_id_user_created_time ON notification_request(tenant_id, originator_entity_type, created_time)
-- STATEMENT --
CREATE INDEX idx_notification_request_tenant_id ON notification_request(tenant_id)
-- STATEMENT --
CREATE INDEX idx_notification_request_rule_id_originator_entity_id ON notification_request(rule_id, originator_entity_id, originator_entity_type)
-- STATEMENT --
CREATE INDEX idx_notification_request_status ON notification_request(status)
-- STATEMENT --
CREATE INDEX idx_notification_id ON notification(id)
-- STATEMENT --
CREATE INDEX idx_notification_notification_request_id ON notification(request_id)
-- STATEMENT --
CREATE INDEX idx_notification_delivery_method_recipient_id_created_time ON notification(delivery_method, recipient_id, created_time)
-- STATEMENT --
CREATE INDEX idx_notification_delivery_method_recipient_id_unread ON notification(delivery_method, recipient_id, status)
-- STATEMENT --
CREATE INDEX idx_resource_etag ON resource(tenant_id, etag(150))
-- STATEMENT --
CREATE INDEX idx_resource_type_public_resource_key ON resource(resource_type, public_resource_key)
