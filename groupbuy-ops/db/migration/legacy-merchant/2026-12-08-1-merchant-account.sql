-- 在团一团共享 MySQL 8 库执行。商城开发者与商家账号均由商家服务管理。
CREATE TABLE IF NOT EXISTS merchant_account (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '商家平台账号 ID',
    email VARCHAR(254) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '保留别名的规范化邮箱',
    password_hash VARCHAR(72) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '带盐的 BCrypt 密码哈希',
    role VARCHAR(32) NOT NULL COMMENT 'MALL_DEVELOPER 商城开发者，MERCHANT 商城发放的商家账号',
    enabled BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否允许登录和使用会话',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_merchant_account_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='团一团商家平台账号';
