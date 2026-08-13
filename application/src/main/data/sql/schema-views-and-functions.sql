DROP VIEW IF EXISTS alarm_info
-- STATEMENT --
CREATE VIEW alarm_info AS
SELECT a.*,
(CASE WHEN a.acknowledged AND a.cleared THEN 'CLEARED_ACK'
      WHEN NOT a.acknowledged AND a.cleared THEN 'CLEARED_UNACK'
      WHEN a.acknowledged AND NOT a.cleared THEN 'ACTIVE_ACK'
      WHEN NOT a.acknowledged AND NOT a.cleared THEN 'ACTIVE_UNACK' END) as status,
COALESCE(CASE WHEN a.originator_type = 0 THEN (select title from tenant where id = a.originator_id)
              WHEN a.originator_type = 1 THEN (select title from customer where id = a.originator_id)
              WHEN a.originator_type = 2 THEN (select email from tb_user where id = a.originator_id)
              WHEN a.originator_type = 3 THEN (select title from dashboard where id = a.originator_id)
              WHEN a.originator_type = 4 THEN (select name from asset where id = a.originator_id)
              WHEN a.originator_type = 5 THEN (select name from device where id = a.originator_id)
              WHEN a.originator_type = 9 THEN (select name from entity_view where id = a.originator_id)
              WHEN a.originator_type = 13 THEN (select name from device_profile where id = a.originator_id)
              WHEN a.originator_type = 14 THEN (select name from asset_profile where id = a.originator_id)
              WHEN a.originator_type = 18 THEN (select name from edge where id = a.originator_id) END
    , 'Deleted') originator_name,
COALESCE(CASE WHEN a.originator_type = 0 THEN (select title from tenant where id = a.originator_id)
              WHEN a.originator_type = 1 THEN (select COALESCE(NULLIF(title, ''), email) from customer where id = a.originator_id)
              WHEN a.originator_type = 2 THEN (select email from tb_user where id = a.originator_id)
              WHEN a.originator_type = 3 THEN (select title from dashboard where id = a.originator_id)
              WHEN a.originator_type = 4 THEN (select COALESCE(NULLIF(label, ''), name) from asset where id = a.originator_id)
              WHEN a.originator_type = 5 THEN (select COALESCE(NULLIF(label, ''), name) from device where id = a.originator_id)
              WHEN a.originator_type = 9 THEN (select name from entity_view where id = a.originator_id)
              WHEN a.originator_type = 13 THEN (select name from device_profile where id = a.originator_id)
              WHEN a.originator_type = 14 THEN (select name from asset_profile where id = a.originator_id)
              WHEN a.originator_type = 18 THEN (select COALESCE(NULLIF(label, ''), name) from edge where id = a.originator_id) END
    , 'Deleted') as originator_label,
u.first_name as assignee_first_name, u.last_name as assignee_last_name, u.email as assignee_email
FROM alarm a
LEFT JOIN tb_user u ON u.id = a.assignee_id;


-- STATEMENT --
DROP VIEW IF EXISTS device_info_active_attribute_view
-- STATEMENT --
CREATE VIEW device_info_active_attribute_view AS
SELECT d.*
       , c.title as customer_title
       , ( case 
             JSON_UNQUOTE(JSON_EXTRACT(c.additional_info, '$.isPublic')) when 'true' then 1 when '1' then 1 else 0 end) as customer_is_public
       , d.type as device_profile_name
       , COALESCE(da.bool_v, '0') as active
FROM device d
         LEFT JOIN customer c ON c.id = d.customer_id
         LEFT JOIN attribute_kv da ON da.entity_type = 'DEVICE' AND da.entity_id = d.id AND da.attribute_type = 'SERVER_SCOPE' AND da.attribute_key = 'active';

-- STATEMENT --
DROP VIEW IF EXISTS device_info_active_ts_view
-- STATEMENT --
CREATE VIEW device_info_active_ts_view AS
SELECT d.*
       , c.title as customer_title
       , ( case 
             JSON_UNQUOTE(JSON_EXTRACT(c.additional_info, '$.isPublic')) when 'true' then 1 when '1' then 1 else 0 end) as customer_is_public
       , d.type as device_profile_name
       , COALESCE(dt.bool_v, '0') as active
FROM device d
         LEFT JOIN customer c ON c.id = d.customer_id
         LEFT JOIN ts_kv_latest dt ON dt.entity_id = d.id and dt.key = (select key_id from ts_kv_dictionary where `key` = 'active');

-- STATEMENT --
DROP VIEW IF EXISTS device_info_view
-- STATEMENT --
CREATE VIEW device_info_view AS SELECT * FROM device_info_active_attribute_view;

/*-------------------------------------------
----------函数及存储过程------------------------
------------------------------------------- */
-- STATEMENT --
DROP FUNCTION IF EXISTS acknowledge_alarm
-- STATEMENT --
CREATE FUNCTION `acknowledge_alarm`(`t_id` varchar(36),`a_id` varchar(36),`a_ts` bigint) RETURNS LONGTEXT CHARSET utf8mb4
BEGIN
    DECLARE  acknowledged1 VARCHAR(5);
    declare modified varchar(5) default 'false';
    declare i int default 0;
    declare result LONGTEXT;
    declare old LONGTEXT;
    CREATE TEMPORARY TABLE alarm_tmp LIKE alarm;
    INSERT INTO alarm_tmp select * from alarm a WHERE a.id = a_id AND a.tenant_id = t_id;
    select count(*) as c into i from alarm_tmp;
    IF i<=0  THEN
                drop TEMPORARY TABLE alarm_tmp;
        RETURN '{\"success\":false}';
    END IF;
        select acknowledged into acknowledged1 from alarm_tmp limit 0,1;
    IF acknowledged1 !='1' THEN
        set modified = 'true';
                UPDATE alarm a SET acknowledged = '1', ack_ts = a_ts WHERE a.id = a_id AND a.tenant_id = t_id;
    END IF;
        select JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared) as a into old from alarm_tmp where id = a_id AND tenant_id = t_id;

        select CONCAT('{\"success\":true,\"modified\":',modified,',\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),',\"old\":',old,'}') as a into result from alarm_info a WHERE a.id = a_id AND a.tenant_id = t_id;
        drop TEMPORARY TABLE alarm_tmp;
    RETURN result;
        
END;


-- STATEMENT --
DROP FUNCTION IF EXISTS assign_alarm
-- STATEMENT --
CREATE FUNCTION `assign_alarm`(`t_id` varchar(36),`a_id` varchar(36),`u_id` varchar(36),`a_ts` bigint) RETURNS LONGTEXT CHARSET utf8mb4
BEGIN
    DECLARE  assigneeId VARCHAR(36);
    declare modified varchar(5) default 'false';
    declare i int default 0;
    declare result LONGTEXT;
    CREATE TEMPORARY TABLE alarm_tmp LIKE alarm;
    INSERT INTO alarm_tmp select * from alarm a WHERE a.id = a_id AND a.tenant_id = t_id;
    select count(*) as c into i from alarm_tmp;
    IF i<=0  THEN
                drop TEMPORARY TABLE alarm_tmp;
        RETURN '{\"success\":false}';
    END IF;
        select assignee_id into assigneeId from alarm_tmp limit 0,1;
    IF assigneeId IS NULL or assigneeId != u_id THEN
        set modified = 'true';
        UPDATE alarm a SET assignee_id = u_id, assign_ts = a_ts WHERE a.id = a_id AND a.tenant_id = t_id;
    END IF;
        select  CONCAT('{\"success\":true,\"modified\":',modified,',\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),'}') as a into result from alarm_info a WHERE a.id = a_id AND a.tenant_id = t_id;
        drop TEMPORARY TABLE alarm_tmp;
    RETURN result;
        
END;

-- STATEMENT --
DROP FUNCTION IF EXISTS clear_alarm
-- STATEMENT --
CREATE  FUNCTION `clear_alarm`(`t_id` varchar(36),`a_id` varchar(36),`a_ts` bigint,`a_details` LONGTEXT) RETURNS LONGTEXT CHARSET utf8mb4
BEGIN
    DECLARE  assigneeId VARCHAR(36);
    declare isCleared varchar(5) default 'false';
    declare i int default 0;
    declare result LONGTEXT;
    CREATE TEMPORARY TABLE alarm_tmp LIKE alarm;
    INSERT INTO alarm_tmp select * from alarm a WHERE a.id = a_id AND a.tenant_id = t_id;
    select count(*) as c into i from alarm_tmp;
    IF i<=0  THEN
                drop TEMPORARY TABLE alarm_tmp;
        RETURN '{\"success\":false}';
    END IF;
        select cleared into isCleared from alarm_tmp limit 0,1;
    IF isCleared !='1' THEN
        set isCleared = 'true';
                IF a_details IS NULL THEN
            UPDATE alarm a SET cleared = '1', clear_ts = a_ts WHERE a.id = a_id AND a.tenant_id = t_id;
        ELSE
            UPDATE alarm a SET cleared = '1', clear_ts = a_ts, additional_info = a_details WHERE a.id = a_id AND a.tenant_id = t_id;
        END IF;
    END IF;
        select  CONCAT('{\"success\":true,\"cleared\":',isCleared,',\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),'}') as a into result from alarm_info a WHERE a.id = a_id AND a.tenant_id = t_id;
        drop TEMPORARY TABLE alarm_tmp;
    RETURN result;
        
END;

-- STATEMENT --
DROP FUNCTION IF EXISTS create_or_update_active_alarm
-- STATEMENT --
CREATE FUNCTION `create_or_update_active_alarm`(`t_id` varchar(36), `c_id` varchar(36), `a_id` varchar(36), `a_created_ts` bigint, `a_o_id` varchar(36), `a_o_type` int, `a_type` varchar(255), `a_severity` varchar(255), `a_start_ts` bigint, `a_end_ts` bigint, `a_details` LONGTEXT, `a_propagate` TINYINT(1), `a_propagate_to_owner` TINYINT(1), `a_propagate_to_tenant` TINYINT(1), `a_propagation_types` LONGTEXT, `a_creation_enabled` TINYINT(1)) RETURNS LONGTEXT CHARSET utf8mb4
BEGIN
        declare nullId varchar(36) default '13814000-1dd2-11b2-8080-808080808080';
    DECLARE  oldId VARCHAR(36);
        declare modified varchar(5) default 'false';
        declare i int default 0;
        declare old LONGTEXT;
        declare result LONGTEXT;
    CREATE TEMPORARY TABLE alarm_tmp LIKE alarm;
    INSERT INTO alarm_tmp SELECT * FROM alarm a WHERE a.tenant_id = t_id AND a.originator_id = a_o_id AND a.type = a_type AND a.cleared = 0 ORDER BY a.start_ts DESC FOR UPDATE;
        select count(*) as c into i from alarm_tmp;
    IF i<=0 THEN
        IF a_creation_enabled = 0 THEN
            drop TEMPORARY TABLE alarm_tmp;
                        RETURN '{\"success\":false}';
        END IF;
        IF c_id = nullId THEN
            set c_id = NULL;
        end if;
        INSERT INTO alarm
            (tenant_id, customer_id, id, created_time,
             originator_id, originator_type, type,
             severity, start_ts, end_ts,
             additional_info,
             propagate, propagate_to_owner, propagate_to_tenant, propagate_relation_types,
             acknowledged, ack_ts,
             cleared, clear_ts,
             assignee_id, assign_ts)
             VALUES
            (t_id, c_id, a_id, a_created_ts,
             a_o_id, a_o_type, a_type,
             a_severity, a_start_ts, a_end_ts,
             a_details,
             a_propagate, a_propagate_to_owner, a_propagate_to_tenant, a_propagation_types,
             '0', 0, '0', 0, NULL, 0);
                select count(*) as c into i from alarm_types where tenant_id=t_id and type=a_type;
                if i=0 then
                    INSERT INTO alarm_types (tenant_id, type) VALUES (t_id, a_type);
                end if;
                select CONCAT('{\"success\":true,\"created\":true,\"modified\":true,\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),'}') as a into result from alarm_info a WHERE a.id = a_id AND a.tenant_id = t_id;

    ELSE
                select id into oldId from alarm_tmp limit 0,1;
        UPDATE alarm a
        SET severity                 = a_severity,
            start_ts                 = a_start_ts,
            end_ts                   = a_end_ts,
            additional_info          = a_details,
            propagate                = a_propagate,
            propagate_to_owner       = a_propagate_to_owner,
            propagate_to_tenant      = a_propagate_to_tenant,
            propagate_relation_types = a_propagation_types
        WHERE a.id = oldId
          AND a.tenant_id = t_id
          AND (NOT (severity <=> a_severity) OR NOT (start_ts <=> a_start_ts) OR NOT (end_ts <=> a_end_ts)
               OR NOT (additional_info <=> a_details) OR NOT (propagate <=> a_propagate)
               OR NOT (propagate_to_owner <=> a_propagate_to_owner)
               OR NOT (propagate_to_tenant <=> a_propagate_to_tenant)
               OR NOT (propagate_relation_types <=> a_propagation_types));
        select row_count() into i;
        IF i > 0 THEN
                        select JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared) as a into old from alarm_tmp where id = oldId AND tenant_id = t_id;
                        select CONCAT('{\"success\":true,\"modified\":true,\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),',\"old\":',old,'}') as a into result from alarm_info a WHERE a.id = oldId AND a.tenant_id = t_id;
        ELSE
                    select CONCAT('{\"success\":true,\"modified\":false,\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),'}') as a into result from alarm_info a WHERE a.id = oldId AND a.tenant_id = t_id;
        END IF;
    END IF;
    drop TEMPORARY TABLE alarm_tmp;
    RETURN result;
END;

-- STATEMENT --
DROP FUNCTION IF EXISTS unassign_alarm
-- STATEMENT --
CREATE  FUNCTION `unassign_alarm`(`t_id` varchar(36),`a_id` varchar(36),`a_ts` bigint) RETURNS LONGTEXT CHARSET utf8mb4
BEGIN
    DECLARE  assigneeId VARCHAR(36);
    declare modified varchar(5) default 'false';
    declare i int default 0;
    declare result LONGTEXT;
    CREATE TEMPORARY TABLE alarm_tmp LIKE alarm;
    INSERT INTO alarm_tmp select * from alarm a WHERE a.id = a_id AND a.tenant_id = t_id;
    select count(*) as c into i from alarm_tmp;
    IF i<=0  THEN
                drop TEMPORARY TABLE alarm_tmp;
        RETURN '{\"success\":false}';
    END IF;
        select assignee_id into assigneeId from alarm_tmp limit 0,1;
    IF assigneeId IS NOT NULL THEN
        set modified = 'true';
        UPDATE alarm a SET assignee_id = NULL, assign_ts = a_ts WHERE a.id = a_id AND a.tenant_id = t_id;
    END IF;
        select  CONCAT('{\"success\":true,\"modified\":',modified,',\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),'}') as a into result from alarm_info a WHERE a.id = a_id AND a.tenant_id = t_id;
        drop TEMPORARY TABLE alarm_tmp;
    RETURN result;
        
END;

-- STATEMENT --
DROP FUNCTION IF EXISTS update_alarm
-- STATEMENT --
CREATE  FUNCTION `update_alarm`(`t_id` varchar(36), `a_id` varchar(36), `a_severity` varchar(255), `a_start_ts` bigint,`a_end_ts` bigint, `a_details` LONGTEXT, `a_propagate` TINYINT(1), `a_propagate_to_owner` TINYINT(1), `a_propagate_to_tenant` TINYINT(1), `a_propagation_types` LONGTEXT) RETURNS LONGTEXT CHARSET utf8mb4
BEGIN
    DECLARE  oldId VARCHAR(36);
        declare modified varchar(5) default 'false';
        declare i int default 0;
        declare old LONGTEXT;
        declare result LONGTEXT;
    CREATE TEMPORARY TABLE alarm_tmp LIKE alarm;
    INSERT INTO alarm_tmp SELECT * FROM alarm a WHERE a.id = a_id AND a.tenant_id = t_id  FOR UPDATE;
        select count(*) as c into i from alarm_tmp;
    IF i<=0 THEN
                drop TEMPORARY TABLE alarm_tmp;
                RETURN '{\"success\":false}';
        end if;
        UPDATE alarm a
    SET severity                 = a_severity,
        start_ts                 = a_start_ts,
        end_ts                   = a_end_ts,
        additional_info          = a_details,
        propagate                = a_propagate,
        propagate_to_owner       = a_propagate_to_owner,
        propagate_to_tenant      = a_propagate_to_tenant,
        propagate_relation_types = a_propagation_types
    WHERE a.id = a_id
      AND a.tenant_id = t_id
      AND (NOT (severity <=> a_severity) OR NOT (start_ts <=> a_start_ts) OR NOT (end_ts <=> a_end_ts)
           OR NOT (additional_info <=> a_details) OR NOT (propagate <=> a_propagate)
           OR NOT (propagate_to_owner <=> a_propagate_to_owner)
           OR NOT (propagate_to_tenant <=> a_propagate_to_tenant)
           OR NOT (propagate_relation_types <=> a_propagation_types));
            select row_count() into i;
            IF i > 0 THEN
                select JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
    'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
    'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
    'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared) as a into old from alarm_tmp where id = a_id AND tenant_id = t_id;
    
                select CONCAT('{\"success\":true,\"modified\":true,\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
    'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
    'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
    'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
    'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),',\"old\":',old,'}') as r into result from alarm_info a WHERE a.id = a_id AND a.tenant_id = t_id;
            ELSE
                select CONCAT('{\"success\":true,\"modified\":false,\"alarm\":',JSON_OBJECT('id',id,'created_time',created_time,'ack_ts',ack_ts,'clear_ts',clear_ts,'additional_info',additional_info,'end_ts',end_ts,
'originator_id',originator_id,'originator_type',originator_type,'propagate',propagate,'severity',severity,'start_ts',start_ts,'assign_ts',assign_ts,
'assignee_id',assignee_id,'tenant_id',tenant_id,'customer_id',customer_id,'propagate_relation_types',propagate_relation_types,'type',type,
'propagate_to_owner',propagate_to_owner,'propagate_to_tenant',propagate_to_tenant,'acknowledged',acknowledged,'cleared',cleared,'status',status,'originator_name',originator_name,
'assignee_first_name',assignee_first_name,'assignee_last_name',assignee_last_name,'assignee_email',assignee_email),'}') as r into result from alarm_info a WHERE a.id = a_id AND a.tenant_id = t_id;
            END IF;
    drop TEMPORARY TABLE alarm_tmp;
    RETURN result;
END;
-- STATEMENT --
DROP VIEW IF EXISTS widget_type_info_view
-- STATEMENT --
CREATE VIEW widget_type_info_view AS
SELECT t.*, COALESCE(JSON_UNQUOTE(JSON_EXTRACT(t.descriptor, '$.type')), '') AS widget_type
FROM widget_type t
