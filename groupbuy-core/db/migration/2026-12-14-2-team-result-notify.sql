-- 在发布整团超时通知前执行。notify_task.notify_url 和 group_buy_team.notify_url
-- 已支持 2048 字符，分别保存任务地址快照和组队绑定地址。
ALTER TABLE group_buy_team_order
    ADD COLUMN timeout_refund TINYINT NOT NULL DEFAULT 0 COMMENT '1 表示开放商城订单由组队超时处理';

-- 回滚应用时保留该列，旧版本读写不依赖它。确定不再需要重建超时通知名单后再移除。
