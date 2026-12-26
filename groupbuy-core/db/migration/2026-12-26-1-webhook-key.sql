-- 先迁移再升级全部 Core，最后发布 OPS。初始版本 0 沿用部署侧密钥。
ALTER TABLE group_buy_mall
    ADD COLUMN webhook_revision INT NOT NULL DEFAULT 0 COMMENT '生成与启用均递增的操作版本',
    ADD COLUMN webhook_active_version INT NULL COMMENT '当前签名密钥生成时的版本',
    ADD COLUMN webhook_active VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '生效密文',
    ADD COLUMN webhook_pending VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '待启用密文';

-- 仅记录操作元数据，不保留已替换的密钥。
CREATE TABLE group_buy_webhook_key_audit (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    revision INT NOT NULL,
    account_id BIGINT NOT NULL COMMENT '商城开发者账号',
    operation VARCHAR(16) NOT NULL COMMENT 'GENERATE 生成或替换待用密钥，ACTIVATE 启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (mall_id, revision)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
