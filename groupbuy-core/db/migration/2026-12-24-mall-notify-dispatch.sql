-- 在 2026-12-04-4-mall-trade-notifications.sql 之后、新版核心发布前执行。
-- 历史待通知及待重试任务保留 NULL，升级后可立即投递。
ALTER TABLE notify_task
    ADD COLUMN next_notify_at DATETIME(3) NULL COMMENT '商城任务最早下次投递时间，NULL 表示没有退避时间',
    ADD KEY idx_notify_task_mall_dispatch (mall_id, notify_type, notify_status, task_type, next_notify_at, id);

-- 回滚应用时可保留列和索引，旧版会按原调度节奏扫描待重试任务。
