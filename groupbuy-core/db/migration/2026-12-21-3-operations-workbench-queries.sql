-- 运营工作台按商城或店铺及交易时间分页，店铺列表按当前时点批量汇总。
-- 执行前确认目标库已应用商城归属和活动运营迁移，使用 EXPLAIN 核对典型商城范围。
ALTER TABLE group_buy_team_order
    ADD KEY idx_operations_mall_lock_page (mall_id, create_time, id),
    ADD KEY idx_operations_shop_lock_page (mall_id, merchant_id, create_time, id);

ALTER TABLE group_buy_team
    ADD KEY idx_operations_mall_team_page (mall_id, start_time, id),
    ADD KEY idx_operations_shop_team_page (mall_id, merchant_id, start_time, id),
    ADD KEY idx_operations_shop_team_active (mall_id, merchant_id, status, end_time);

ALTER TABLE activity
    ADD KEY idx_operations_shop_activity_active (mall_id, merchant_id, status, end_time);

-- 回退应用可保留索引。必要时使用 ALTER TABLE … DROP INDEX 分别撤销上述新增索引。
