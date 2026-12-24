-- 在 2026-12-24-mall-platform-notify.sql 后执行。历史商城可继续由平台管理员管理。
ALTER TABLE group_buy_mall
    ADD COLUMN owner_account_id BIGINT NULL COMMENT '首任内部开发者的运营账号 ID，历史商城及外部商城为空',
    ADD KEY idx_group_buy_mall_scope_owner_id (mall_scope, owner_account_id, mall_id);
