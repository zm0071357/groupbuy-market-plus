-- 预留字段与成员变更使用同一商城行锁，数据库仅记录尝试标识和失效时间。
ALTER TABLE ops_developer_mall
    ADD COLUMN credential_issuance_attempt_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL
        COMMENT '当前凭证签发尝试标识';
ALTER TABLE ops_developer_mall
    ADD COLUMN credential_issuance_expires_at DATETIME(3) NULL COMMENT '凭证签发预留失效时间';
