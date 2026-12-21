-- 核验地址由商城开发者维护，网络目标由部署配置限制，凭证只保存密文。
CREATE TABLE ops_shop_authorization_configuration (
    mall_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    verification_url VARCHAR(1024) NOT NULL COMMENT '登记的商城授权核验 HTTPS 地址',
    credential_ciphertext VARBINARY(640) NOT NULL COMMENT '绑定商城及核验地址的服务凭证密文',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后变更时间',
    PRIMARY KEY (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
