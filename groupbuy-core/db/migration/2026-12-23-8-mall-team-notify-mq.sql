-- 部署前对已有库执行。历史组队和通知保持原类型，新增列允许为空。
ALTER TABLE group_buy_team
    ADD COLUMN notify_exchange VARCHAR(255) NULL COMMENT '商城组队开团时保存的 MQ 交换机';

ALTER TABLE notify_task
    ADD COLUMN notify_exchange VARCHAR(255) NULL COMMENT '商城结果通知保存的 MQ 交换机';

-- 回滚应用前暂停创建 MQ 组队并处理其余在途组队及通知。保留新增列供恢复。
