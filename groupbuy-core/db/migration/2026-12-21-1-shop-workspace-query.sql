-- 首批商铺工作区按商城、商铺及活动主键倒序分页。
-- 执行前确认已完成商城活动归属迁移。
ALTER TABLE activity
    ADD KEY idx_shop_workspace_activity_page (mall_id, merchant_id, id);
