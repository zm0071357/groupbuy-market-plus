-- 每个商城一份独立商品服务配置，出站地址与凭证在同一次写入中更新。
CREATE TABLE ops_mall_sku_service (
    mall_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    search_url VARCHAR(1024) NOT NULL COMMENT '商城 SKU 搜索 HTTPS 地址',
    verify_url VARCHAR(1024) NOT NULL COMMENT '商城 SKU 批量复核 HTTPS 地址',
    credential_ciphertext VARBINARY(640) NOT NULL COMMENT '绑定商城及两个商品服务地址的凭证密文',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后变更时间',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
