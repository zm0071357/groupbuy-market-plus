-- 新活动保存自身的老带新门槛。旧映射保留 NULL，继续使用原商城门槛。
ALTER TABLE sc_sku_activity
    ADD COLUMN customer_new_days INT NULL COMMENT '活动的新客注册天数门槛',
    ADD COLUMN customer_max_completed_orders INT NULL COMMENT '活动的新客已完成订单数上限',
    ADD CONSTRAINT chk_sc_sku_activity_customer_rule CHECK (
        (customer_new_days IS NULL AND customer_max_completed_orders IS NULL)
        OR (customer_new_days IS NOT NULL AND customer_max_completed_orders IS NOT NULL
            AND customer_new_days >= 1 AND customer_max_completed_orders >= 0)
    );
