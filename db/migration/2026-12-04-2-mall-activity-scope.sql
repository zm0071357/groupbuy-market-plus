-- 在现有活动管理及档位迁移完成后执行。历史商品与活动使用空归属继续服务原商城。
-- 既有 goods_id 和商品路由唯一约束继续生效，开放商品使用中台内部商品号。
ALTER TABLE sku
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '接入商城标识',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识',
    ADD COLUMN external_goods_id VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL COMMENT '商城侧商品标识',
    ADD UNIQUE KEY uk_mall_merchant_goods (mall_id, merchant_id, external_goods_id),
    ADD KEY idx_mall_merchant_sku_page (mall_id, merchant_id, id);

ALTER TABLE group_buy_activity_admin
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '接入商城标识',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识',
    ADD KEY idx_mall_merchant_activity_page (mall_id, merchant_id, id);

ALTER TABLE activity
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '接入商城标识',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识';

ALTER TABLE sc_sku_activity
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '接入商城标识',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识';
