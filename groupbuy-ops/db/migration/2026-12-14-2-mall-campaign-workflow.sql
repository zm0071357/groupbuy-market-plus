-- 复用历史报名主键，避免新旧核心活动登记编号冲突。
ALTER TABLE ops_campaign
    MODIFY COLUMN name VARCHAR(100) NOT NULL,
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN campaign_rules TEXT NULL,
    ADD INDEX idx_ops_campaign_mall_period (mall_id, status, start_time, end_time);

ALTER TABLE ops_campaign_submission
    MODIFY COLUMN goods_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    MODIFY COLUMN member_price DECIMAL(12,2) NULL,
    ADD COLUMN shop_account_id BIGINT NULL,
    ADD COLUMN offer_json TEXT NULL,
    ADD COLUMN needs_offline TINYINT(1) NOT NULL DEFAULT 0,
    ADD INDEX idx_ops_submission_offline (needs_offline, retry_after, id);

CREATE TABLE ops_mall_campaign_guard (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY
) ENGINE=InnoDB;

CREATE TABLE ops_mall_campaign_grant (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    account_id BIGINT NOT NULL,
    can_publish TINYINT(1) NOT NULL,
    can_review TINYINT(1) NOT NULL,
    PRIMARY KEY (mall_id, account_id),
    KEY idx_ops_mall_campaign_grant_account (account_id, mall_id)
) ENGINE=InnoDB;
