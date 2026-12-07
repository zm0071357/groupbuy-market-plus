-- 大促规则和商品提报独立保存。商品维度的活动继续由拼团核心管理。
CREATE TABLE ops_campaign (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(64) NOT NULL,
    registration_start TIMESTAMP(3) NOT NULL,
    registration_end TIMESTAMP(3) NOT NULL,
    start_time TIMESTAMP(3) NOT NULL,
    end_time TIMESTAMP(3) NOT NULL,
    target_count INT NOT NULL,
    valid_minutes INT NOT NULL,
    rules VARCHAR(2000) NOT NULL,
    status VARCHAR(16) NOT NULL
);

CREATE TABLE ops_campaign_mall (
    campaign_id BIGINT NOT NULL,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (campaign_id, mall_id),
    KEY idx_ops_campaign_mall (mall_id, campaign_id)
);

CREATE TABLE ops_campaign_submission (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    campaign_id BIGINT NOT NULL,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    goods_id VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    member_price DECIMAL(12,2) NOT NULL,
    submitter_id VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    reason VARCHAR(500),
    activity_id BIGINT,
    retry_after TIMESTAMP(3),
    UNIQUE KEY uk_ops_campaign_product (campaign_id, mall_id, merchant_id, goods_id),
    KEY idx_ops_submission_status (status, retry_after, id),
    KEY idx_ops_submission_campaign (campaign_id, id),
    KEY idx_ops_submission_scope (mall_id, merchant_id, goods_id, campaign_id)
);

-- 报价审批按具体商品串行，行锁只覆盖审核事务。
CREATE TABLE ops_campaign_product_lock (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    goods_id VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    PRIMARY KEY (mall_id, merchant_id, goods_id)
);
