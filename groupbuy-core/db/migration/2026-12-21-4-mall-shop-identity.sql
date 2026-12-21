-- 接入商城直接使用本商城的店铺编号。统一店铺列的长度和精确比较规则，商城归属仍由 mall_id 限定。
-- 在 2026-12-21-3 之后、同批应用新版核心和 OPS 前执行。适用于尚未使用旧平台店铺编号的首版数据库。
ALTER TABLE sku
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE group_buy_activity_admin
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE activity
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE sc_sku_activity
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号',
    MODIFY COLUMN eligibility_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NULL COMMENT '老带新活动所属商城侧店铺，NULL 为不限新老客';

ALTER TABLE group_buy_team
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号',
    MODIFY COLUMN eligibility_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NULL COMMENT '开团时保存的老带新商城侧店铺';

ALTER TABLE group_buy_team_order
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE notify_task
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '回调归属的商城侧店铺编号';

ALTER TABLE group_buy_campaign_product
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin DEFAULT NULL COMMENT '活动归属的商城侧店铺编号';

ALTER TABLE group_buy_skip_account
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE group_buy_skip_record
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT '' COMMENT '商城侧店铺编号';

ALTER TABLE group_buy_shop_daily_publication
    MODIFY COLUMN merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号';
