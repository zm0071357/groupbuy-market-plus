-- 老带新查询地址按已接入商城保存，凭证与商城和查询地址一起绑定。
CREATE TABLE ops_mall_customer_profile_configuration (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    profile_url VARCHAR(1024) NOT NULL COMMENT '部署允许的用户资格查询 HTTPS 地址',
    credential_ciphertext VARBINARY(1024) NOT NULL COMMENT '与商城和查询地址绑定的 Bearer 凭证密文',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近配置更新时间',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
