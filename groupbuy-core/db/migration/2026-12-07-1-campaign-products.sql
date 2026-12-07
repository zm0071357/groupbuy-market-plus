-- 依赖 2026-12-04-2-mall-activity-scope.sql，先升级表结构再部署大促发布入口。
-- 既有普通团无需回填。回滚代码时保留此表，恢复大促发布能力后仍可按原报名编号重试。
CREATE TABLE group_buy_campaign_product (
    submission_id BIGINT NOT NULL COMMENT '运营平台商品报名编号',
    activity_id BIGINT DEFAULT NULL COMMENT '核心活动编号，未发布时为空',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL COMMENT '活动归属商城',
    merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '活动归属店铺',
    is_offline TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已关闭，关闭后禁止重新发布',
    PRIMARY KEY (submission_id),
    UNIQUE KEY uk_campaign_product_activity (activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台大促商品发布记录';
