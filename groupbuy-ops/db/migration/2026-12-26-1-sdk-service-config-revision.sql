-- 在开发者商城成员关系迁移后执行。先升级所有 OPS 写入实例，再开放批量配置。
-- 旧配置从版本 0 开始，回滚应用时保留新增列，禁止重置版本。
ALTER TABLE ops_developer_mall
    ADD COLUMN service_config_revision BIGINT NOT NULL DEFAULT 0 COMMENT '商城服务配置版本';
