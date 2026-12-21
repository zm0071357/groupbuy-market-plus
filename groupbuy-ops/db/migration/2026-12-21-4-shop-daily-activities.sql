-- 店铺日常拼团按现有单店关联隔离，配置和最终价与发布版本在同一行提交。
CREATE TABLE ops_shop_daily_activity (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '日常活动幂等编号',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    merchant_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
    version BIGINT NOT NULL COMMENT '配置和状态并发版本',
    status VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    sku_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    goods_name VARCHAR(256) NOT NULL,
    original_price DECIMAL(10,2) NOT NULL COMMENT '最后一次成功保存时商城原价，元',
    spec_json JSON NOT NULL COMMENT '一个 SKU 的完整配置和最终价',
    start_at DATETIME(3) NOT NULL,
    end_at DATETIME(3) NOT NULL,
    publication_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '核心排期发布幂等键',
    activity_id VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '核心活动编号',
    reason VARCHAR(256) NULL COMMENT '可公开的最新处理结果',
    next_attempt_at DATETIME(3) NULL COMMENT '开场、结束或重试时间；处理中用作领取租期',
    PRIMARY KEY (id),
    KEY idx_shop_daily_scope (mall_id, merchant_id, start_at, id),
    KEY idx_shop_daily_period (mall_id, merchant_id, sku_id, start_at, end_at),
    KEY idx_shop_daily_due (next_attempt_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='店铺日常拼团排期';
