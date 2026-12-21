-- 应用前确认已部署商城归属、大促价格快照、活动结束及支付补报相关前序迁移。
CREATE TABLE group_buy_shop_daily_publication (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '商城号',
    merchant_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '店铺号',
    daily_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '运营服务当前店铺的日常活动编号',
    activity_id BIGINT DEFAULT NULL COMMENT '核心活动编号，未开场时为空',
    publication_request TEXT NULL COMMENT '已生效报价快照，用于幂等校验',
    stopped TINYINT(1) NOT NULL DEFAULT 0 COMMENT '已关闭并禁止再次开场',
    PRIMARY KEY (mall_id, merchant_id, daily_id),
    UNIQUE KEY uk_shop_daily_activity (activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商铺日常拼团核心生效记录';
-- 回滚应用时保留此表、活动、订单及报价快照，避免重试生成重复活动。
