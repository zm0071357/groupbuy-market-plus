-- 先执行商城接入和商品活动归属迁移。执行前用 SHOW CREATE TABLE 检查商品号列宽及索引。
-- 两张交易表的 goods_id 必须可保存 32 字符的内部商品号，out_trade_no 必须可保存 64 字符。
-- 订单原价、折扣及实付列保留原精度。
-- team_id 和 order_id 必须保持全局唯一，供内部组队、库存和消息关联使用。
-- 目标库若另有只按 out_trade_no 或 user_id + out_trade_no 的全局唯一索引，
-- 按真实索引名称另行调整，检查两家商城使用相同订单号都可成功插入。

ALTER TABLE group_buy_team
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '归属商城，空表示历史数据',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识',
    ADD KEY idx_team_mall_activity (mall_id, merchant_id, activity_id);

ALTER TABLE group_buy_team_order
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '归属商城，空表示历史数据',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '商城内商家标识',
    ADD COLUMN external_goods_id VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL COMMENT '外部商品号锁单快照',
    ADD COLUMN requested_team_id VARCHAR(64) NULL COMMENT '锁单请求明确指定的组队',
    ADD COLUMN requested_invite_id VARCHAR(64) NULL COMMENT '锁单请求指定的邀请码',
    ADD COLUMN requested_tier_id BIGINT NULL COMMENT '锁单请求明确指定的档位',
    ADD COLUMN reported_paid_amount DECIMAL(14,2) NULL COMMENT '最近一次异常上报的实付金额，单位为元',
    ADD COLUMN reported_paid_at DATETIME(3) NULL COMMENT '最近一次异常上报的支付时间',
    ADD COLUMN mall_order_scope VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin
        GENERATED ALWAYS AS (NULLIF(mall_id, '')) STORED COMMENT '非空商城才约束订单号唯一',
    ADD UNIQUE KEY uk_mall_trade_no (mall_order_scope, out_trade_no),
    ADD KEY idx_mall_trade_lookup (mall_id, out_trade_no);
