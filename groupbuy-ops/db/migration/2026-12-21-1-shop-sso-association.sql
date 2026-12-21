-- 单店首次接入。旧逻辑的账号及申请表独立保留，本表按新入口成功进入的事实建立关联。
CREATE TABLE ops_shop_sso_association (
    merchant_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团核心店铺编号',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    external_shop_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号，区分大小写',
    first_access_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '首次成功进入时间',
    PRIMARY KEY (merchant_id),
    CONSTRAINT uk_ops_shop_sso_mall_shop UNIQUE (mall_id, external_shop_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商铺单点登录首次接入关系';
