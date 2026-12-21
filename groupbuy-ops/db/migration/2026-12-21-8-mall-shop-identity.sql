-- 商城编号与商城侧店铺编号共同标识店铺。首次成功接入只记这对编号，无需分配平台店铺号。
-- 在 2026-12-21-7 之后、同批应用新版核心和 OPS 前执行。适用于尚未使用旧平台店铺编号的首版数据库。
ALTER TABLE ops_shop_sso_association
    DROP PRIMARY KEY,
    DROP INDEX uk_ops_shop_sso_mall_shop,
    DROP COLUMN merchant_id,
    ADD PRIMARY KEY (mall_id, external_shop_id);

ALTER TABLE ops_campaign_submission
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';

ALTER TABLE ops_campaign_product_lock
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';

ALTER TABLE ops_shop_daily_activity
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';

ALTER TABLE ops_shop_campaign_enrollment
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号',
    MODIFY COLUMN external_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';
