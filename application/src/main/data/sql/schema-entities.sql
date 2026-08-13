
CREATE TABLE IF NOT EXISTS tb_schema_settings
(
    schema_version bigint NOT NULL,
    CONSTRAINT tb_schema_settings_pkey PRIMARY KEY (schema_version)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS admin_settings (
    id varchar(36) NOT NULL,
    tenant_id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    json_value text,
    `key` varchar(255),
    PRIMARY KEY (`id`)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS alarm (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    ack_ts bigint,
    clear_ts bigint,
    additional_info varchar(2000),
    end_ts bigint,
    originator_id VARCHAR(36),
    originator_type integer,
    propagate TINYINT(1),
    severity varchar(255),
    start_ts bigint,
    assign_ts bigint DEFAULT 0,
    assignee_id VARCHAR(36),
    tenant_id VARCHAR(36),
    customer_id VARCHAR(36),
    propagate_relation_types varchar(1000),
    type varchar(255),
    propagate_to_owner TINYINT(1),
    propagate_to_tenant TINYINT(1),
    acknowledged TINYINT(1),
    cleared TINYINT(1),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS alarm_comment (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    alarm_id varchar(36) NOT NULL,
    user_id varchar(36),
    type varchar(255) NOT NULL,
    `comment` text,
    PRIMARY KEY (id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS entity_alarm (
    tenant_id varchar(36) NOT NULL,
    entity_type varchar(32),
    entity_id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    alarm_type varchar(255) NOT NULL,
    customer_id varchar(36),
    alarm_id varchar(36),
    PRIMARY KEY (entity_id, alarm_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS audit_log (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    tenant_id varchar(36),
    customer_id varchar(36),
    entity_id varchar(36),
    entity_type varchar(255),
    entity_name varchar(255),
    user_id varchar(36),
    user_name varchar(255),
    action_type varchar(255),
    action_data text,
    action_status varchar(255),
    action_failure_details text,
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS attribute_kv (
  entity_type varchar(200),
  entity_id varchar(36),
  attribute_type varchar(200),
  attribute_key varchar(200),
  bool_v TINYINT(1),
  str_v text,
  long_v bigint,
  dbl_v double precision,
  json_v json,
  last_update_ts bigint,
  PRIMARY KEY (entity_type, entity_id, attribute_type, attribute_key)
);
-- STATEMENT --

-- ----------------------------
-- 后续要对clazz创建外键
-- ----------------------------
CREATE TABLE IF NOT EXISTS component_descriptor (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    actions varchar(255),
    clazz varchar(255),
    configuration_descriptor text,
    configuration_version int DEFAULT 0,
    name varchar(255),
    scope varchar(255),
    type varchar(255),
    clustering_mode varchar(255),
    has_queue_name TINYINT(1) DEFAULT '0',
    UNIQUE INDEX `unique_clazz`(`clazz`),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS customer (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(255),
    address varchar(255),
    address2 varchar(255),
    city varchar(255),
    country varchar(255),
    email varchar(255),
    phone varchar(255),
    state varchar(255),
    tenant_id varchar(36),
    title varchar(255),
    zip varchar(255),
    external_id varchar(36),
    PRIMARY KEY(id),
    CONSTRAINT customer_external_id_unq_key UNIQUE (tenant_id, external_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS dashboard (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    configuration LONGTEXT,
    assigned_customers text,
    tenant_id varchar(36),
    title varchar(255),
    mobile_hide TINYINT(1) DEFAULT '0',
    mobile_order int,
    image text,
    external_id varchar(36),
    PRIMARY KEY(id),
    CONSTRAINT dashboard_external_id_unq_key UNIQUE (tenant_id, external_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS rule_chain (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(255),
    configuration text,
    name varchar(255),
    type varchar(255),
    first_rule_node_id varchar(36),
    root TINYINT(1),
    debug_mode TINYINT(1),
    tenant_id varchar(36),
    external_id varchar(36),
     PRIMARY KEY(id),
     CONSTRAINT rule_chain_external_id_unq_key UNIQUE (tenant_id, external_id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS rule_node (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    rule_chain_id varchar(36),
    additional_info varchar(255),
    configuration_version int DEFAULT 0,
    configuration text,
    type varchar(255),
    name varchar(255),
    debug_mode TINYINT(1),
    singleton_mode TINYINT(1),
    queue_name varchar(255),
    external_id varchar(36),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS rule_node_state (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    rule_node_id varchar(36) NOT NULL,
    entity_type varchar(32) NOT NULL,
    entity_id varchar(36) NOT NULL,
    state_data text NOT NULL,
    PRIMARY KEY(id),
    CONSTRAINT rule_node_state_unq_key UNIQUE (rule_node_id, entity_id),
    CONSTRAINT fk_rule_node_state_node_id FOREIGN KEY (rule_node_id) REFERENCES rule_node(id) ON DELETE CASCADE
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS ota_package (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    tenant_id varchar(36) NOT NULL,
    device_profile_id varchar(36) ,
    type varchar(32) NOT NULL,
    title varchar(255) NOT NULL,
    version varchar(255) NOT NULL,
    tag varchar(255),
    url varchar(255),
    file_name varchar(255),
    content_type varchar(255),
    checksum_algorithm varchar(32),
    checksum varchar(1020),
    data longblob,
    data_size bigint,
    additional_info varchar(255),
    PRIMARY KEY(id),
    CONSTRAINT ota_package_tenant_title_version_unq_key UNIQUE (tenant_id, title, version)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS queue (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    tenant_id varchar(36),
    name varchar(255),
    topic varchar(255),
    poll_interval int,
    partitions int,
    consumer_per_partition TINYINT(1),
    pack_processing_timeout bigint,
    submit_strategy varchar(255),
    processing_strategy varchar(255),
    additional_info varchar(255),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS asset_profile (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    name varchar(255),
    image text,
    description varchar(255),
    is_default TINYINT(1),
    tenant_id varchar(36),
    default_rule_chain_id varchar(36),
    default_dashboard_id varchar(36),
    default_queue_name varchar(255),
    default_edge_rule_chain_id varchar(36),
    external_id varchar(36),
    PRIMARY KEY (id),
    CONSTRAINT asset_profile_name_unq_key UNIQUE (tenant_id, name),
    CONSTRAINT asset_profile_external_id_unq_key UNIQUE (tenant_id, external_id),
    CONSTRAINT fk_default_rule_chain_asset_profile FOREIGN KEY (default_rule_chain_id) REFERENCES rule_chain(id),
    CONSTRAINT fk_default_dashboard_asset_profile FOREIGN KEY (default_dashboard_id) REFERENCES dashboard(id),
    CONSTRAINT fk_default_edge_rule_chain_asset_profile FOREIGN KEY (default_edge_rule_chain_id) REFERENCES rule_chain(id)
    );
-- STATEMENT --



CREATE TABLE IF NOT EXISTS asset (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(255),
    customer_id varchar(36),
    asset_profile_id varchar(36) NOT NULL,
    name varchar(255),
    label varchar(255),
    tenant_id varchar(36),
    type varchar(255),
    external_id varchar(36),
     PRIMARY KEY (id),
     CONSTRAINT asset_name_unq_key UNIQUE (tenant_id, name),
    CONSTRAINT asset_external_id_unq_key UNIQUE (tenant_id, external_id),
    CONSTRAINT fk_asset_profile FOREIGN KEY (asset_profile_id) REFERENCES asset_profile(id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS device_profile (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    name varchar(255),
    type varchar(255),
    image text,
    transport_type varchar(255),
    provision_type varchar(255),
    profile_data json,
    description varchar(255),
    is_default TINYINT(1),
    tenant_id varchar(36),
    firmware_id varchar(36),
    software_id varchar(36),
    default_rule_chain_id varchar(36),
    default_dashboard_id varchar(36),
    default_queue_name varchar(255),
    provision_device_key varchar(255),
    default_edge_rule_chain_id varchar(36),
    external_id varchar(36),
    PRIMARY KEY (id),
    CONSTRAINT device_profile_name_unq_key UNIQUE (tenant_id, name),
    CONSTRAINT device_provision_key_unq_key UNIQUE (provision_device_key),
    CONSTRAINT device_profile_external_id_unq_key UNIQUE (tenant_id, external_id),
    CONSTRAINT fk_default_rule_chain_device_profile FOREIGN KEY (default_rule_chain_id) REFERENCES rule_chain(id),
    CONSTRAINT fk_default_dashboard_device_profile FOREIGN KEY (default_dashboard_id) REFERENCES dashboard(id),
    CONSTRAINT fk_firmware_device_profile FOREIGN KEY (firmware_id) REFERENCES ota_package(id),
    CONSTRAINT fk_software_device_profile FOREIGN KEY (software_id) REFERENCES ota_package(id),
    CONSTRAINT fk_default_edge_rule_chain_device_profile FOREIGN KEY (default_edge_rule_chain_id) REFERENCES rule_chain(id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS yys_product (
    prod_id bigint NOT NULL,
    prod_name varchar(255),
    prod_company varchar(255),
    prod_model varchar(255),
    prod_kind varchar(255),
    prod_type varchar(255),
    net_type varchar(255),
    net_connect_type varchar(255),
    transport_protocol varchar(255),
    prod_desc varchar(255),
    prod_pic varchar(255),
    created_by varchar(255),
    created_time bigint,
    updated_by varchar(255),
    updated_time bigint,
    publish_staus varchar(255),
    cert_way varchar(255),
    remark varchar(255),
    customer_id varchar(36),
    tenant_id varchar(36),
    PRIMARY KEY (prod_id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS yys_product_kind (
    prod_kind_id bigint NOT NULL,
    kind_name varchar(255),
    root_level int,
    father_kind varchar(255),
    kind_idx int,
    updated_by varchar(255),
    updated_time bigint,
    created_by varchar(255),
    created_time bigint,
    remark varchar(255),
    PRIMARY KEY (prod_kind_id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS yys_product_manufactor (
    prod_manufactor_id bigint NOT NULL,
    company_name varchar(255),
    company_address varchar(255),
    company_contact varchar(255),
    contact_phone varchar(255),
    contact_wechat varchar(255),
    company_desc varchar(255),
    updated_by varchar(255),
    updated_time bigint,
    created_by varchar(255),
    created_time bigint,
    remark varchar(255),
    PRIMARY KEY (prod_manufactor_id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS device (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(255),
    customer_id varchar(36),
    device_profile_id varchar(36) NOT NULL,
    device_data json,
    type varchar(255),
    name varchar(255),
    label varchar(255),
    tenant_id varchar(36),
    firmware_id varchar(36),
    software_id varchar(36),
    external_id varchar(36),
    prod_id varchar(36),
    PRIMARY KEY (id),
    CONSTRAINT device_name_unq_key UNIQUE (tenant_id, name),
    CONSTRAINT device_external_id_unq_key UNIQUE (tenant_id, external_id),
    CONSTRAINT fk_device_profile FOREIGN KEY (device_profile_id) REFERENCES device_profile(id),
    CONSTRAINT fk_firmware_device FOREIGN KEY (firmware_id) REFERENCES ota_package(id),
    CONSTRAINT fk_software_device FOREIGN KEY (software_id) REFERENCES ota_package(id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS device_credentials (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    credentials_id varchar(255),
    credentials_type varchar(255),
    credentials_value varchar(255),
    device_id varchar(36),
    PRIMARY KEY (id),
    CONSTRAINT device_credentials_id_unq_key UNIQUE (credentials_id),
    CONSTRAINT device_credentials_device_id_unq_key UNIQUE (device_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS rule_node_debug_event (
    id varchar(36) NOT NULL,
    tenant_id varchar(36) NOT NULL ,
    ts bigint NOT NULL,
    entity_id varchar(36) NOT NULL,
    service_id varchar(255),
    e_type varchar(255),
    e_entity_id varchar(36),
    e_entity_type varchar(255),
    e_msg_id varchar(36),
    e_msg_type varchar(255),
    e_data_type varchar(255),
    e_relation_type varchar(255),
    e_data varchar(1000),
    e_metadata varchar(1000),
    e_error varchar(1000),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS rule_chain_debug_event (
    id varchar(36) NOT NULL,
    tenant_id varchar(36) NOT NULL,
    ts bigint NOT NULL,
    entity_id varchar(36) NOT NULL,
    service_id varchar(255) NOT NULL,
    e_message varchar(1000),
    e_error varchar(1000),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS stats_event (
    id varchar(36) NOT NULL,
    tenant_id varchar(36) NOT NULL,
    ts bigint NOT NULL,
    entity_id varchar(36) NOT NULL,
    service_id varchar(255) NOT NULL,
    e_messages_processed bigint NOT NULL,
    e_errors_occurred bigint NOT NULL,
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS lc_event (
    id varchar(36) NOT NULL,
    tenant_id varchar(36) NOT NULL,
    ts bigint NOT NULL,
    entity_id varchar(36) NOT NULL,
    service_id varchar(255) NOT NULL,
    e_type varchar(255) NOT NULL,
    e_success TINYINT(1) NOT NULL,
    e_error varchar(2000),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS error_event (
    id varchar(36) NOT NULL,
    tenant_id varchar(36) NOT NULL,
    ts bigint NOT NULL,
    entity_id varchar(36) NOT NULL,
    service_id varchar(255) NOT NULL,
    e_method varchar(255) NOT NULL,
    e_error varchar(2000),
    PRIMARY KEY (id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS relation (
    from_id varchar(36),
    from_type varchar(100),
    to_id varchar(36),
    to_type varchar(100),
    relation_type_group varchar(200),
    relation_type varchar(100),
    additional_info varchar(255),
    PRIMARY KEY (from_id, from_type, relation_type_group, relation_type, to_id, to_type)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS tb_user (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(255),
    authority varchar(255),
    customer_id varchar(36),
    email varchar(255),
    first_name varchar(255),
    last_name varchar(255),
    phone varchar(255),
    tenant_id varchar(36),
    UNIQUE INDEX `unique_email`(`email`),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS tenant_profile (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    name varchar(255),
    profile_data json,
    description varchar(255),
    is_default TINYINT(1),
    isolated_tb_core TINYINT(1),
    isolated_tb_rule_engine TINYINT(1),
    UNIQUE INDEX `unique_name`(`name`),
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS tenant (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(255),
    tenant_profile_id varchar(36) NOT NULL,
    address varchar(255),
    address2 varchar(255),
    city varchar(255),
    country varchar(255),
    email varchar(255),
    phone varchar(255),
    region varchar(255),
    state varchar(255),
    title varchar(255),
    zip varchar(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_tenant_profile FOREIGN KEY (tenant_profile_id) REFERENCES tenant_profile(id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS user_credentials (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    activate_token varchar(255) UNIQUE,
    enabled TINYINT(1),
    password varchar(255),
    reset_token varchar(255) UNIQUE,
    user_id varchar(36) UNIQUE,
    additional_info VARCHAR(2000) DEFAULT '{}',
    UNIQUE INDEX `unique_a_token`(`activate_token`),
    UNIQUE INDEX `unique_r_token`(`reset_token`),
    UNIQUE INDEX `unique_uid`(`user_id`),
    PRIMARY KEY (id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS widget_type (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    fqn varchar(512),
    descriptor longtext,
    name varchar(255),
    tenant_id varchar(36),
    image text,
    deprecated TINYINT(1) NOT NULL DEFAULT '0',
    description varchar(1024),
    tags text,
    external_id varchar(36),
    PRIMARY KEY (id),
    UNIQUE INDEX `uq_widget_type_fqn`(tenant_id, fqn),
    UNIQUE INDEX  `widget_type_external_id_unq_key` (tenant_id, external_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS widgets_bundle (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    alias varchar(255),
    tenant_id varchar(36),
    title varchar(255),
    image text,
    description varchar(1024),
    widgets_bundle_order int,
    external_id varchar(36),
    PRIMARY KEY (id),
    UNIQUE INDEX `uq_widgets_bundle_alias`(tenant_id, alias),
    UNIQUE INDEX `widgets_bundle_external_id_unq_key`(tenant_id, external_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS widgets_bundle_widget (
    widgets_bundle_id varchar(36) NOT NULL,
    widget_type_id varchar(36) NOT NULL,
    widget_type_order int NOT NULL DEFAULT 0,
    PRIMARY KEY (widgets_bundle_id, widget_type_id),
    CONSTRAINT fk_widgets_bundle FOREIGN KEY (widgets_bundle_id) REFERENCES widgets_bundle(id) ON DELETE CASCADE,
    CONSTRAINT fk_widget_type FOREIGN KEY (widget_type_id) REFERENCES widget_type(id) ON DELETE CASCADE
);
-- STATEMENT --

/*
CONSTRAINT entity_view_external_id_unq_key UNIQUE (tenant_id, external_id)
*/
CREATE TABLE IF NOT EXISTS entity_view (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    entity_id varchar(36),
    entity_type varchar(255),
    tenant_id varchar(36),
    customer_id varchar(36),
    type varchar(255),
    name varchar(255),
    `keys` text,
    start_ts bigint,
    end_ts bigint,
    additional_info varchar(1000),
    external_id varchar(36),
    PRIMARY KEY (id),
    UNIQUE INDEX `entity_view_external_id_unq_key`(tenant_id, external_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS ts_kv_latest
(
    entity_id varchar(36) NOT NULL,
    `key` int NOT NULL,
    ts bigint NOT NULL,
    bool_v TINYINT(1),
    str_v text,
    long_v bigint,
    dbl_v double precision,
    json_v json,
    PRIMARY KEY (entity_id, `key`)
);
-- STATEMENT --



CREATE TABLE IF NOT EXISTS ts_kv_dictionary
(
    `key` varchar(255) NOT NULL,
    key_id int NOT NULL AUTO_INCREMENT,
    PRIMARY KEY (`key`),
    UNIQUE KEY ts_kv_dictionary_key_id_unq (key_id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS oauth2_params (
    id varchar(36) NOT NULL,
    enabled TINYINT(1),
    tenant_id varchar(36),
    created_time bigint NOT NULL,
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS oauth2_registration (
    id varchar(36) NOT NULL,
    oauth2_params_id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(1000),
    client_id varchar(255),
    client_secret varchar(2048),
    authorization_uri varchar(255),
    token_uri varchar(255),
    scope varchar(255),
    platforms varchar(255),
    user_info_uri varchar(255),
    user_name_attribute_name varchar(255),
    jwk_set_uri varchar(255),
    client_authentication_method varchar(255),
    login_button_label varchar(255),
    login_button_icon varchar(255),
    allow_user_creation TINYINT(1),
    activate_user TINYINT(1),
    type varchar(31),
    basic_email_attribute_key varchar(31),
    basic_first_name_attribute_key varchar(31),
    basic_last_name_attribute_key varchar(31),
    basic_tenant_name_strategy varchar(31),
    basic_tenant_name_pattern varchar(255),
    basic_customer_name_pattern varchar(255),
    basic_default_dashboard_name varchar(255),
    basic_always_full_screen TINYINT(1),
    custom_url varchar(255),
    custom_username varchar(255),
    custom_password varchar(255),
    custom_send_token TINYINT(1),
    PRIMARY KEY (id),
    CONSTRAINT fk_registration_oauth2_params FOREIGN KEY (oauth2_params_id) REFERENCES oauth2_params(id) ON DELETE CASCADE
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS oauth2_domain (
    id varchar(36) NOT NULL,
    oauth2_params_id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    domain_name varchar(255),
    domain_scheme varchar(31),
    PRIMARY KEY (id),
    CONSTRAINT fk_domain_oauth2_params FOREIGN KEY (oauth2_params_id) REFERENCES oauth2_params(id) ON DELETE CASCADE,
    unique index  `oauth2_domain_unq_key` (oauth2_params_id, domain_name, domain_scheme)
);
-- STATEMENT --



CREATE TABLE IF NOT EXISTS oauth2_mobile (
    id varchar(36) NOT NULL,
    oauth2_params_id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    pkg_name varchar(255),
    app_secret varchar(2048),
    PRIMARY KEY (id),
    CONSTRAINT fk_mobile_oauth2_params FOREIGN KEY (oauth2_params_id) REFERENCES oauth2_params(id) ON DELETE CASCADE,
    unique index  `oauth2_mobile_unq_key` (oauth2_params_id, pkg_name)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS oauth2_client_registration_template (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(1000),
    provider_id varchar(255),
    authorization_uri varchar(255),
    token_uri varchar(255),
    scope varchar(255),
    user_info_uri varchar(255),
    user_name_attribute_name varchar(255),
    jwk_set_uri varchar(255),
    client_authentication_method varchar(255),
    type varchar(31),
    basic_email_attribute_key varchar(31),
    basic_first_name_attribute_key varchar(31),
    basic_last_name_attribute_key varchar(31),
    basic_tenant_name_strategy varchar(31),
    basic_tenant_name_pattern varchar(255),
    basic_customer_name_pattern varchar(255),
    basic_default_dashboard_name varchar(255),
    basic_always_full_screen TINYINT(1),
    comment varchar(1000),
    login_button_icon varchar(255),
    login_button_label varchar(255),
    help_link varchar(255),
    PRIMARY KEY (id),
    unique index  `oauth2_template_provider_id_unq_key` (provider_id)
);
-- STATEMENT --


-- Deprecated
CREATE TABLE IF NOT EXISTS oauth2_client_registration_info (
    id varchar(36) NOT NULL,
    enabled TINYINT(1),
    created_time bigint NOT NULL,
    additional_info varchar(1000),
    client_id varchar(255),
    client_secret varchar(255),
    authorization_uri varchar(255),
    token_uri varchar(255),
    scope varchar(255),
    user_info_uri varchar(255),
    user_name_attribute_name varchar(255),
    jwk_set_uri varchar(255),
    client_authentication_method varchar(255),
    login_button_label varchar(255),
    login_button_icon varchar(255),
    allow_user_creation TINYINT(1),
    activate_user TINYINT(1),
    type varchar(31),
    basic_email_attribute_key varchar(31),
    basic_first_name_attribute_key varchar(31),
    basic_last_name_attribute_key varchar(31),
    basic_tenant_name_strategy varchar(31),
    basic_tenant_name_pattern varchar(255),
    basic_customer_name_pattern varchar(255),
    basic_default_dashboard_name varchar(255),
    basic_always_full_screen TINYINT(1),
    custom_url varchar(255),
    custom_username varchar(255),
    custom_password varchar(255),
    custom_send_token TINYINT(1),
    PRIMARY KEY (id)
);
-- STATEMENT --

-- Deprecated
CREATE TABLE IF NOT EXISTS oauth2_client_registration (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    domain_name varchar(255),
    domain_scheme varchar(31),
    client_registration_info_id varchar(36),
    PRIMARY KEY (id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS api_usage_state (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    tenant_id varchar(36),
    entity_type varchar(32),
    entity_id varchar(36),
    transport varchar(32),
    db_storage varchar(32),
    re_exec varchar(32),
    js_exec varchar(32),
    email_exec varchar(32),
    sms_exec varchar(32),
    alarm_exec varchar(32),
    tbel_exec varchar(32),
    PRIMARY KEY (id),
    unique index  `api_usage_state_unq_key` (tenant_id, entity_id)
);
-- STATEMENT --

/*
    CONSTRAINT resource_unq_key UNIQUE (tenant_id, resource_type, resource_key)
*/
CREATE TABLE IF NOT EXISTS resource (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    tenant_id varchar(36) NOT NULL,
    title varchar(255) NOT NULL,
    resource_type varchar(32) NOT NULL,
    resource_key varchar(255) NOT NULL,
    search_text varchar(255),
    file_name varchar(255) NOT NULL,
    data longblob,
    etag varchar(1000),
    descriptor text,
    preview longblob,
    is_public TINYINT(1) DEFAULT '1',
    public_resource_key varchar(32),
    external_id varchar(36),
    PRIMARY KEY (id),
    unique index  `resource_unq_key`  (tenant_id, resource_type, resource_key),
    unique index  `resource_public_key_unq_key` (public_resource_key)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS edge (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    additional_info varchar(1000),
    customer_id varchar(36),
    root_rule_chain_id varchar(36),
    type varchar(255),
    name varchar(255),
    label varchar(255),
    routing_key varchar(255),
    secret varchar(255),
    tenant_id varchar(36),
    PRIMARY KEY (id),
    unique index  `edge_name_unq_key`  (tenant_id, name),
    unique index  `edge_routing_key_unq_key`  (routing_key)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS edge_event (
    seq_id BIGINT NOT NULL AUTO_INCREMENT,
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    edge_id varchar(36),
    edge_event_type varchar(255),
    edge_event_uid varchar(255),
    entity_id varchar(36),
    edge_event_action varchar(255),
    body text,
    tenant_id varchar(36),
    ts bigint NOT NULL,
    PRIMARY KEY (seq_id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS rpc (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    tenant_id varchar(36) NOT NULL,
    device_id varchar(36) NOT NULL,
    expiration_time bigint NOT NULL,
    request text NOT NULL,
    response text,
    additional_info text,
    status varchar(255) NOT NULL,
    PRIMARY KEY (id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS user_auth_settings (
    id varchar(36) NOT NULL,
    created_time bigint NOT NULL,
    user_id varchar(36) NOT NULL,
    two_fa_settings varchar(1000),
    PRIMARY KEY (id),
    CONSTRAINT `fk_user_auth_settings_user_id` FOREIGN KEY (`user_id`) REFERENCES `tb_user` (`id`) ON DELETE NO ACTION ON UPDATE NO ACTION,
  CONSTRAINT `user_auth_settings_user_id_key` UNIQUE (`user_id`)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS notification_target (
    id VARChar(36) NOT NULL,
    created_time BIGINT NOT NULL,
    tenant_id VARChar(36) NOT NULL,
    name VARCHAR(255) NOT NULL,
    configuration text NOT NULL,
    external_id  VARCHAR(36) ,
    PRIMARY KEY (id),
    unique index  `uq_notification_target_name`  (tenant_id, name),
    unique index  `uq_notification_target_external_id` (tenant_id, external_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS notification_template (
    id VARChar(36) NOT NULL,
    created_time BIGINT NOT NULL,
    tenant_id VARChar(36) NOT NULL,
    name VARCHAR(255) NOT NULL,
    notification_type VARCHAR(50) NOT NULL,
    configuration text NOT NULL,
    external_id  VARCHAR(36) ,
    PRIMARY KEY (id),
    unique index  `uq_notification_template_name`  (tenant_id, name),
    unique index  `uq_notification_template_external_id` (tenant_id, external_id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS notification_rule (
    id VARChar(36) NOT NULL,
    created_time BIGINT NOT NULL,
    tenant_id VARChar(36) NOT NULL,
    name VARCHAR(255) NOT NULL,
    enabled TINYINT(1) NOT NULL DEFAULT '1',
    template_id VARChar(36) NOT NULL,
    trigger_type VARCHAR(50) NOT NULL,
    trigger_config VARCHAR(1000) NOT NULL,
    recipients_config text NOT NULL,
    additional_config VARCHAR(255),
    external_id  VARCHAR(36) ,
    PRIMARY KEY (id),
    CONSTRAINT `fk_notification_rule_template_id` FOREIGN KEY (`template_id`) REFERENCES notification_template(id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    UNIQUE index `uq_notification_rule_name`  (tenant_id, name),
    UNIQUE index `uq_notification_rule_external_id` (tenant_id, external_id)
);
-- STATEMENT --

CREATE TABLE IF NOT EXISTS notification_request (
    id VARChar(36) NOT NULL,
    created_time BIGINT NOT NULL,
    tenant_id VARChar(36) NOT NULL,
    targets text NOT NULL,
    template_id  VARCHAR(36) ,
    template text,
    info text,
    additional_config VARCHAR(1000),
    originator_entity_id  VARCHAR(36) ,
    originator_entity_type VARCHAR(32),
    rule_id VARChar(36) NULL,
    status VARCHAR(32),
    stats text,
    PRIMARY KEY (id)
);
-- STATEMENT --


CREATE TABLE IF NOT EXISTS notification (
    id VARChar(36) NOT NULL,
    created_time BIGINT NOT NULL,
    request_id VARChar(36) NULL,
    recipient_id VARChar(36) NOT NULL,
    type VARCHAR(50) NOT NULL,
    delivery_method VARCHAR(50) NOT NULL DEFAULT 'WEB',
    subject VARCHAR(255),
    body VARCHAR(1000) NOT NULL,
    additional_config VARCHAR(1000),
    status VARCHAR(32),
    PRIMARY KEY (id)
);
-- STATEMENT --

/*
    CONSTRAINT fk_user_id FOREIGN KEY (user_id) REFERENCES tb_user(id) ON DELETE CASCADE,
*/
CREATE TABLE IF NOT EXISTS user_settings (
    user_id varchar(36) NOT NULL,
    type VARCHAR(50) NOT NULL,
    settings JSON,
    PRIMARY KEY (user_id, type),
    CONSTRAINT fk_user_id FOREIGN KEY (user_id) REFERENCES tb_user(id) ON DELETE CASCADE
);
-- STATEMENT --

/*
    CONSTRAINT tenant_id_type_unq_key UNIQUE (tenant_id, type),
    CONSTRAINT fk_entity_tenant_id FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
*/
CREATE TABLE IF NOT EXISTS alarm_types (
    tenant_id varchar(36) NOT NULL,
    type varchar(255) NOT NULL,
    unique index `tenant_id_type_unq_key` (tenant_id, type),
    CONSTRAINT fk_entity_tenant_id FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
-- STATEMENT --



CREATE TABLE IF NOT EXISTS ts_kv (
  entity_id varchar(36) NOT NULL,
  `key` int NOT NULL,
  ts bigint NOT NULL,
  bool_v TINYINT(1),
  str_v text,
  long_v int8,
  dbl_v float,
  json_v json,
  PRIMARY KEY (entity_id, `key`, ts)
);
-- STATEMENT --
INSERT IGNORE INTO tb_schema_settings (schema_version) VALUES (3006004)
