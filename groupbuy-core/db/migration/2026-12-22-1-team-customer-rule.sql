-- 老带新组队保存开团时的注册天数和完成订单数门槛。
-- 历史组队的空快照沿用 7 天、3 笔，普通拼团保持为空。
ALTER TABLE group_buy_team
    ADD COLUMN customer_new_days INT NULL COMMENT '开团时的新客注册天数门槛',
    ADD COLUMN customer_max_completed_orders INT NULL COMMENT '开团时的新客已完成订单数上限',
    ADD CONSTRAINT chk_group_buy_team_customer_rule CHECK (
        (customer_new_days IS NULL AND customer_max_completed_orders IS NULL)
        OR (customer_new_days IS NOT NULL AND customer_max_completed_orders IS NOT NULL
            AND customer_new_days >= 1 AND customer_max_completed_orders >= 0)
    );
