-- 暂停商城接入配置写入，迁移后同时升级拼团核心与运营服务，再恢复写入。
CREATE TABLE ops_mall_bearer_policy (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    global_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '全局发送 Bearer，关闭时按各接口设置',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE ops_shop_authorization_configuration
    MODIFY COLUMN credential_ciphertext VARBINARY(640) NULL COMMENT '绑定商城及核验地址的服务凭证密文',
    ADD COLUMN bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送店铺授权核验凭证';

ALTER TABLE ops_mall_shop_directory_configuration
    MODIFY COLUMN credential_ciphertext VARBINARY(640) NULL COMMENT '与商城和目录地址绑定的调用凭证密文',
    ADD COLUMN bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送店铺资料服务凭证';

ALTER TABLE ops_mall_customer_profile_configuration
    MODIFY COLUMN credential_ciphertext VARBINARY(1024) NULL COMMENT '与商城和查询地址绑定的 Bearer 凭证密文',
    ADD COLUMN bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送用户资格查询凭证';

ALTER TABLE ops_mall_sku_service
    MODIFY COLUMN search_url VARCHAR(1024) NULL COMMENT '商城 SKU 搜索 HTTPS 地址',
    MODIFY COLUMN verify_url VARCHAR(1024) NULL COMMENT '商城 SKU 批量复核 HTTPS 地址',
    MODIFY COLUMN credential_ciphertext VARBINARY(640) NULL COMMENT '迁移前共用凭证密文，供旧版识别历史配置',
    ADD COLUMN search_credential_ciphertext VARBINARY(640) NULL COMMENT 'SKU 搜索凭证密文',
    ADD COLUMN verify_credential_ciphertext VARBINARY(640) NULL COMMENT 'SKU 复核凭证密文',
    ADD COLUMN search_bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送 SKU 搜索凭证',
    ADD COLUMN verify_bearer_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否发送 SKU 复核凭证',
    ADD COLUMN legacy_shared_mode TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否仍可通过旧接口同时配置两项凭证',
    ADD COLUMN search_credential_legacy TINYINT(1) NOT NULL DEFAULT 0 COMMENT '搜索凭证是否使用历史双地址绑定',
    ADD COLUMN verify_credential_legacy TINYINT(1) NOT NULL DEFAULT 0 COMMENT '复核凭证是否使用历史双地址绑定',
    ADD COLUMN legacy_search_url VARCHAR(1024) NULL COMMENT '历史密文绑定的搜索地址',
    ADD COLUMN legacy_verify_url VARCHAR(1024) NULL COMMENT '历史密文绑定的复核地址';

-- 让历史配置继续发送凭证。旧 SKU 密文绑定两个地址，保留快照用于读取，
-- 首次换发任一接口凭证时，新密文改用单接口地址绑定。
START TRANSACTION;
UPDATE ops_shop_authorization_configuration SET bearer_enabled = 1 WHERE credential_ciphertext IS NOT NULL;
UPDATE ops_mall_shop_directory_configuration SET bearer_enabled = 1 WHERE credential_ciphertext IS NOT NULL;
UPDATE ops_mall_customer_profile_configuration SET bearer_enabled = 1 WHERE credential_ciphertext IS NOT NULL;
UPDATE ops_mall_sku_service
SET search_credential_ciphertext = credential_ciphertext,
    verify_credential_ciphertext = credential_ciphertext,
    search_bearer_enabled = 1,
    verify_bearer_enabled = 1,
    legacy_shared_mode = 1,
    search_credential_legacy = 1,
    verify_credential_legacy = 1,
    legacy_search_url = search_url,
    legacy_verify_url = verify_url
WHERE credential_ciphertext IS NOT NULL;
COMMIT;
