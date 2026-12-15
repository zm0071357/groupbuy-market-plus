-- 大促报价固定在首次生效时的单件原价，普通活动保持空值。
ALTER TABLE sc_sku_activity
    ADD COLUMN campaign_original_price DECIMAL(12, 2) NULL COMMENT '大促首次生效时的单件原价';

ALTER TABLE group_buy_campaign_product
    ADD COLUMN campaign_request TEXT NULL COMMENT '用于幂等比较的已审大促报名意图';

-- 旧账本记录使用空商城和店铺，保持原有份额与历史订单关联。
ALTER TABLE group_buy_skip_account
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '',
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (mall_id, merchant_id, user_id, source, channel);

ALTER TABLE group_buy_skip_record
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '';

ALTER TABLE sku
    ADD COLUMN enabled TINYINT NOT NULL DEFAULT 1 COMMENT '商城同步的上架状态，1 为上架';
