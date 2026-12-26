-- 共享 MySQL 8。先升级数据库，再升级 Core 与 OPS，最后发布前端。
-- 仅外部商城使用的模拟回调地址，绝不能作为开团结果目标的默认值。
ALTER TABLE group_buy_mall ADD COLUMN diagnostic_url VARCHAR(1024) NULL COMMENT '经批准的专用联调通知地址';
