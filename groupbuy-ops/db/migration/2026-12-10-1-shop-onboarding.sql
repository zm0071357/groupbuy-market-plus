-- 在 2026-12-07-3 运营权限迁移后执行。新增商铺经营关系及申请审核，历史商城申请不迁移。
CREATE TABLE ops_shop_account (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_shop_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    shop_name VARCHAR(120) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ops_shop_account_mall_shop UNIQUE (mall_id, external_shop_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE ops_shop_application (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_shop_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    submission_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    submission_fingerprint CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    shop_name VARCHAR(120) NOT NULL,
    phone VARCHAR(32) NOT NULL,
    email VARCHAR(254) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_REVIEW',
    version BIGINT NOT NULL DEFAULT 0,
    rejection_reason VARCHAR(500),
    shop_account_id BIGINT,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ops_shop_application_mall_shop UNIQUE (mall_id, external_shop_id),
    CONSTRAINT uk_ops_shop_application_submission UNIQUE (mall_id, submission_key),
    CONSTRAINT uk_ops_shop_application_account UNIQUE (shop_account_id),
    CONSTRAINT fk_ops_shop_application_account FOREIGN KEY (shop_account_id) REFERENCES ops_shop_account (id),
    KEY idx_ops_shop_application_status_id (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE ops_shop_application_review (
    application_id BIGINT NOT NULL,
    application_version BIGINT NOT NULL,
    reviewer_id BIGINT NOT NULL,
    decision VARCHAR(20) NOT NULL,
    reason VARCHAR(500),
    reviewed_at DATETIME(3) NOT NULL,
    PRIMARY KEY (application_id, application_version),
    CONSTRAINT fk_ops_shop_application_review FOREIGN KEY (application_id) REFERENCES ops_shop_application (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order) VALUES
    ('onboarding:shop-application', 'onboarding', '商铺入驻审核', 'MENU', 85),
    ('onboarding:shop-application:list', 'onboarding:shop-application', '查看商铺申请', 'ACTION', 86),
    ('onboarding:shop-application:review', 'onboarding:shop-application', '审核商铺申请', 'ACTION', 87);

INSERT INTO ops_role_permission (role_code, permission_code) VALUES
    ('OPERATOR', 'onboarding:shop-application'),
    ('OPERATOR', 'onboarding:shop-application:list'),
    ('OPERATOR', 'onboarding:shop-application:review');
