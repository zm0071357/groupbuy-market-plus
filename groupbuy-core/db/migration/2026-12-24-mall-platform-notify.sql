-- 在 2026-12-23-8-mall-team-notify-mq.sql 后执行。存量商城归入开放平台，新团使用 HTTPS。
-- 既有组队、任务使用各自已保存的通道和路由，无须更新。
ALTER TABLE group_buy_mall
    ADD COLUMN mall_scope VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'EXTERNAL' COMMENT '商城归属 EXTERNAL 或 INTERNAL',
    ADD COLUMN notify_type VARCHAR(4) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'HTTP' COMMENT '新团通知通道 HTTP 或 MQ',
    ADD COLUMN trade_callback_url VARCHAR(2048) NULL COMMENT '新增组队的 HTTPS 交易通知地址',
    ADD COLUMN mq_exchange VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '新增 MQ 组队的交换机',
    ADD COLUMN mq_routing_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '新增 MQ 组队的精确路由键',
    ADD KEY idx_group_buy_mall_scope_id (mall_scope, mall_id),
    ADD UNIQUE KEY uk_group_buy_mall_mq_destination (mq_exchange, mq_routing_key);
