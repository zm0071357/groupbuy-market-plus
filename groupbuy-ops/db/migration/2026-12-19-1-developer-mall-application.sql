-- 在商城入驻恢复迁移之后执行。原状态、商城编号及历史商铺审核回调原样保留。
ALTER TABLE ops_mall_application
    MODIFY COLUMN callback_url VARCHAR(2048) NULL;
ALTER TABLE ops_mall_application
    ADD COLUMN legal_entity VARCHAR(200) NULL;
ALTER TABLE ops_mall_application
    ADD COLUMN website VARCHAR(2048) NULL;
