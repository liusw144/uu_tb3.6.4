-- MySQL 5.7/8.x upgrade from ThingsBoard 3.6.0 to 3.6.1.
ALTER TABLE widget_type ADD COLUMN tags TEXT NULL
-- STATEMENT --
ALTER TABLE widgets_bundle ADD COLUMN widgets_bundle_order INT NULL
-- STATEMENT --
ALTER TABLE api_usage_state ADD COLUMN tbel_exec VARCHAR(32) NULL
-- STATEMENT --
UPDATE api_usage_state SET tbel_exec = js_exec WHERE tbel_exec IS NULL
-- STATEMENT --
CREATE INDEX idx_notification_notification_request_id ON notification(request_id)
-- STATEMENT --
CREATE INDEX idx_notification_request_tenant_id ON notification_request(tenant_id)
-- STATEMENT --
DELETE wbw FROM widgets_bundle_widget wbw
LEFT JOIN widgets_bundle wb ON wb.id = wbw.widgets_bundle_id
LEFT JOIN widget_type wt ON wt.id = wbw.widget_type_id
WHERE wb.tenant_id <> wt.tenant_id
