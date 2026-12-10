-- 在商铺入驻表迁移后执行。新联系人开户时预留邮箱，首次设置密码前禁止普通登录。
ALTER TABLE merchant_account
    MODIFY COLUMN password_hash VARCHAR(72) CHARACTER SET ascii COLLATE ascii_bin NULL
        COMMENT 'BCrypt 密码哈希，待激活联系人为空';

ALTER TABLE platform_login_identity
    ADD COLUMN pending_email VARCHAR(254) NULL COMMENT '开户时预留的规范化邮箱',
    ADD COLUMN claimed_email VARCHAR(254) GENERATED ALWAYS AS (COALESCE(verified_email, pending_email)) STORED
        COMMENT '横跨待激活和已验证状态的全局唯一邮箱',
    ADD CONSTRAINT uk_platform_login_claimed_email UNIQUE (claimed_email),
    ADD CONSTRAINT ck_platform_login_pending_email CHECK (
        pending_email IS NULL OR (account_type = 'MERCHANT' AND verified_email IS NULL)
    );

CREATE TABLE IF NOT EXISTS ops_shop_membership (
    shop_account_id BIGINT NOT NULL COMMENT '平台商铺经营账号 ID',
    merchant_account_id BIGINT UNSIGNED NOT NULL COMMENT '外部联系人登录账号 ID',
    status VARCHAR(32) NOT NULL COMMENT '待激活、待确认、有效或已撤销',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (shop_account_id, merchant_account_id),
    KEY idx_ops_shop_membership_owner (merchant_account_id, status, shop_account_id),
    CONSTRAINT fk_ops_shop_membership_shop FOREIGN KEY (shop_account_id) REFERENCES ops_shop_account (id),
    CONSTRAINT fk_ops_shop_membership_merchant FOREIGN KEY (merchant_account_id) REFERENCES merchant_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='开放平台商铺授权';
