-- 首页待审列表按本次入队时间稳定分页，商城工作台保存最近一次取到的店名。
ALTER TABLE ops_mall_application ADD KEY idx_onboarding_workbench_queue (status, updated_at, id);
ALTER TABLE ops_shop_sso_association ADD COLUMN workbench_shop_name VARCHAR(128) NULL
    COMMENT '最近一次核验接口或店铺目录确认的店铺名称';
ALTER TABLE ops_shop_daily_activity ADD KEY idx_mall_workbench_daily (mall_id, start_at, id);
