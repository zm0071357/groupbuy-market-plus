-- 新商城通知使用独立事件号，旧通知的 mall_event_id 为空，继续按原任务类型补偿。
-- 执行前核查 task_id 至少可容纳 MALL_REFUND: 加现有 order_id 的最大长度。
ALTER TABLE notify_task
    ADD COLUMN mall_event_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '商城回调事件号',
    ADD COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '回调归属商城',
    ADD COLUMN merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '回调归属商家',
    ADD COLUMN mall_out_trade_no VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL COMMENT '商城关单或退款的外部订单号',
    ADD COLUMN refund_result_status VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '实际退款状态，空表示非退款',
    ADD COLUMN refund_result_no VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL COMMENT '商城返回的退款单号',
    ADD COLUMN refund_result_time DATETIME(3) NULL COMMENT '商城完成退款的时间',
    ADD UNIQUE KEY uk_notify_task_mall_event (mall_event_id),
    ADD KEY idx_notify_task_mall_page (mall_id, id),
    ADD KEY idx_notify_task_mall_pending (notify_status, task_type, id),
    ADD KEY idx_notify_task_mall_refund (mall_id, merchant_id, mall_out_trade_no);
