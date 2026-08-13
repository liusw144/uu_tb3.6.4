CREATE TABLE IF NOT EXISTS ts_kv_dictionary (
    `key` VARCHAR(255) NOT NULL,
    key_id INT NOT NULL AUTO_INCREMENT,
    PRIMARY KEY (`key`),
    UNIQUE KEY ts_kv_dictionary_key_id_unq (key_id)
)
-- STATEMENT --
CREATE TABLE IF NOT EXISTS ts_kv_latest (
    entity_id VARCHAR(36) NOT NULL,
    `key` INT NOT NULL,
    ts BIGINT NOT NULL,
    bool_v TINYINT(1),
    str_v LONGTEXT,
    long_v BIGINT,
    dbl_v DOUBLE,
    json_v JSON,
    PRIMARY KEY (entity_id, `key`)
)
-- STATEMENT --
CREATE TABLE IF NOT EXISTS ts_kv (
    entity_id VARCHAR(36) NOT NULL,
    `key` INT NOT NULL,
    ts BIGINT NOT NULL,
    bool_v TINYINT(1),
    str_v LONGTEXT,
    long_v BIGINT,
    dbl_v DOUBLE,
    json_v JSON,
    PRIMARY KEY (entity_id, `key`, ts)
)
