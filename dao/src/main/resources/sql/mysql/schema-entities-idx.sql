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

CREATE INDEX idx_alarm_originator_alarm_type ON alarm(originator_id, type, start_ts);
-- STATEMENT --
CREATE INDEX idx_alarm_originator_created_time ON alarm(originator_id, created_time);
-- STATEMENT --
CREATE INDEX idx_alarm_tenant_created_time ON alarm(tenant_id, created_time);
-- STATEMENT --
CREATE INDEX idx_alarm_originator_alarm_type_active ON alarm(originator_id, type, cleared);
-- STATEMENT --
CREATE INDEX idx_alarm_tenant_alarm_type_created_time ON alarm(tenant_id, type, created_time);
-- STATEMENT --
CREATE INDEX idx_alarm_tenant_assignee_created_time ON alarm(tenant_id, assignee_id, created_time);
-- STATEMENT --
CREATE INDEX idx_entity_alarm_created_time ON entity_alarm(tenant_id, entity_id, created_time);
-- STATEMENT --
CREATE INDEX idx_entity_alarm_entity_id_alarm_type_created_time ON entity_alarm(tenant_id, entity_id, alarm_type, created_time);
-- STATEMENT --
CREATE INDEX idx_entity_alarm_alarm_id ON entity_alarm(alarm_id);
-- STATEMENT --
CREATE INDEX idx_relation_to_id ON relation(relation_type_group, to_type, to_id);
-- STATEMENT --
CREATE INDEX idx_relation_from_id ON relation(relation_type_group, from_type, from_id);
-- STATEMENT --
CREATE INDEX idx_device_customer_id ON device(tenant_id, customer_id);
-- STATEMENT --
CREATE INDEX idx_device_customer_id_and_type ON device(tenant_id, customer_id, type);
-- STATEMENT --
CREATE INDEX idx_device_type ON device(tenant_id, type);
-- STATEMENT --
CREATE INDEX idx_device_device_profile_id ON device(tenant_id, device_profile_id);
-- STATEMENT --
CREATE INDEX idx_asset_customer_id ON asset(tenant_id, customer_id);
-- STATEMENT --
CREATE INDEX idx_asset_customer_id_and_type ON asset(tenant_id, customer_id, type);
-- STATEMENT --
CREATE INDEX idx_asset_type ON asset(tenant_id, type);
-- STATEMENT --
CREATE INDEX idx_asset_profile_id ON asset(tenant_id, asset_profile_id);
-- STATEMENT --
CREATE INDEX idx_attribute_kv_by_key_and_last_update_ts ON attribute_kv(entity_id, attribute_key, last_update_ts);
-- STATEMENT --
CREATE INDEX idx_audit_log_tenant_id_and_created_time ON audit_log(tenant_id, created_time);
-- STATEMENT --
CREATE INDEX idx_audit_log_created_time ON audit_log(created_time);
-- STATEMENT --
CREATE INDEX idx_edge_event_tenant_id_and_created_time ON edge_event(tenant_id, created_time);
-- STATEMENT --
CREATE INDEX idx_edge_event_tenant_id_edge_id_created_time ON edge_event(tenant_id, edge_id, created_time);
-- STATEMENT --
CREATE INDEX idx_edge_event_ts ON edge_event(ts);
-- STATEMENT --
CREATE UNIQUE INDEX idx_edge_event_id ON edge_event(id);
-- STATEMENT --
CREATE INDEX idx_rpc_tenant_id_device_id ON rpc(tenant_id, device_id);
-- STATEMENT --
CREATE INDEX idx_rule_node_external_id ON rule_node(rule_chain_id, external_id);
-- STATEMENT --
CREATE INDEX idx_rule_node_type_id_configuration_version ON rule_node(type, id, configuration_version);
-- STATEMENT --
CREATE INDEX idx_api_usage_state_entity_id ON api_usage_state(entity_id);
-- STATEMENT --
CREATE INDEX idx_alarm_comment_alarm_id ON alarm_comment(alarm_id);
-- STATEMENT --
CREATE INDEX idx_notification_target_tenant_id_created_time ON notification_target(tenant_id, created_time);
-- STATEMENT --
CREATE INDEX idx_notification_template_tenant_id_created_time ON notification_template(tenant_id, created_time);
-- STATEMENT --
CREATE INDEX idx_notification_rule_tenant_id_trigger_type_created_time ON notification_rule(tenant_id, trigger_type, created_time);
-- STATEMENT --
CREATE INDEX idx_notification_request_tenant_id_user_created_time ON notification_request(tenant_id, originator_entity_type, created_time);
-- STATEMENT --
CREATE INDEX idx_notification_request_tenant_id ON notification_request(tenant_id);
-- STATEMENT --
CREATE INDEX idx_notification_request_rule_id_originator_entity_id ON notification_request(rule_id, originator_entity_id, originator_entity_type);
-- STATEMENT --
CREATE INDEX idx_notification_request_status ON notification_request(status);
-- STATEMENT --
CREATE INDEX idx_notification_notification_request_id ON notification(request_id);
-- STATEMENT --
CREATE INDEX idx_notification_delivery_method_recipient_id_created_time ON notification(delivery_method, recipient_id, created_time);
-- STATEMENT --
CREATE INDEX idx_notification_delivery_method_recipient_id_unread ON notification(delivery_method, recipient_id, status);
-- STATEMENT --
CREATE INDEX idx_resource_etag ON resource(tenant_id, etag(150));
-- STATEMENT --
CREATE INDEX idx_resource_type_public_resource_key ON resource(resource_type, public_resource_key);
-- STATEMENT --
CREATE INDEX idx_rule_node_debug_event_tenant_entity_ts ON rule_node_debug_event(tenant_id, entity_id, ts);
-- STATEMENT --
CREATE INDEX idx_rule_node_debug_event_ts ON rule_node_debug_event(ts);
-- STATEMENT --
CREATE INDEX idx_rule_chain_debug_event_tenant_entity_ts ON rule_chain_debug_event(tenant_id, entity_id, ts);
-- STATEMENT --
CREATE INDEX idx_rule_chain_debug_event_ts ON rule_chain_debug_event(ts);
-- STATEMENT --
CREATE INDEX idx_stats_event_tenant_entity_ts ON stats_event(tenant_id, entity_id, ts);
-- STATEMENT --
CREATE INDEX idx_stats_event_ts ON stats_event(ts);
-- STATEMENT --
CREATE INDEX idx_lc_event_tenant_entity_ts ON lc_event(tenant_id, entity_id, ts);
-- STATEMENT --
CREATE INDEX idx_lc_event_ts ON lc_event(ts);
-- STATEMENT --
CREATE INDEX idx_error_event_tenant_entity_ts ON error_event(tenant_id, entity_id, ts);
-- STATEMENT --
CREATE INDEX idx_error_event_ts ON error_event(ts);
