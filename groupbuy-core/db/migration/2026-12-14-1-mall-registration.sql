-- 直接登记商城时只签发接入凭证，入驻联调使用的旧地址保留给既有入驻流程。
-- 回滚时需先为本版本新增且需要旧通知能力的商城补齐联调地址，再恢复非空约束。
ALTER TABLE group_buy_mall
    MODIFY COLUMN callback_url VARCHAR(2048) NULL COMMENT '入驻联调地址，直接登记为空';
