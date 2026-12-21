-- 商城运营工作台按已关联店铺编号批量拉取资料。
CREATE TABLE ops_mall_shop_directory_configuration (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    directory_url VARCHAR(1024) NOT NULL COMMENT '已批准的店铺资料 HTTPS 地址',
    credential_ciphertext VARBINARY(640) NOT NULL COMMENT '与商城和目录地址绑定的调用凭证密文',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近配置更新时间',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
