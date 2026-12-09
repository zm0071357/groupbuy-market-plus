-- 团一团共享 MySQL 8。账户密码、状态和权限继续由各自账户表持有。
CREATE TABLE IF NOT EXISTS platform_login_identity (
    account_type VARCHAR(16) NOT NULL COMMENT 'OPERATOR 运营账号或 MERCHANT 商家账号',
    account_id BIGINT NOT NULL COMMENT '账号在所属空间的编号',
    username VARCHAR(64) NOT NULL COMMENT '唯一登录名，商家账号保留前导零',
    verified_email VARCHAR(254) NULL COMMENT '已验证的规范化邮箱，未绑定时为空',
    PRIMARY KEY (account_type, account_id),
    CONSTRAINT uk_platform_login_username UNIQUE (username),
    CONSTRAINT uk_platform_login_email UNIQUE (verified_email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='开放平台唯一登录标识';
