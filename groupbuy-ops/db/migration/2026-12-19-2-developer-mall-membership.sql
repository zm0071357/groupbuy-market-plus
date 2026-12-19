-- 商城开发者工作区。每商城一条负责人记录，每商城、账号一条成员关系。
CREATE TABLE ops_developer_mall (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    mall_name VARCHAR(100) NOT NULL,
    owner_account_id BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (mall_id),
    CONSTRAINT fk_developer_mall_owner FOREIGN KEY (owner_account_id) REFERENCES merchant_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_developer_mall_member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    account_id BIGINT UNSIGNED NOT NULL,
    permissions VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '逗号分隔的开发者权限码，空串为普通成员',
    PRIMARY KEY (id),
    CONSTRAINT uk_developer_mall_account UNIQUE (mall_id, account_id),
    KEY idx_developer_member_account_page (account_id, id),
    KEY idx_developer_member_mall_page (mall_id, id),
    CONSTRAINT fk_developer_member_mall FOREIGN KEY (mall_id) REFERENCES ops_developer_mall (mall_id),
    CONSTRAINT fk_developer_member_account FOREIGN KEY (account_id) REFERENCES merchant_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_developer_mall_invitation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    email VARCHAR(254) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    permissions VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    expires_at DATETIME(3) NOT NULL COMMENT '邀请失效时刻，从创建起 72 小时',
    issued_by BIGINT UNSIGNED NOT NULL,
    accepted_by BIGINT UNSIGNED NULL,
    status VARCHAR(16) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_developer_invite_email_page (email, status, id),
    KEY idx_developer_invite_mall_page (mall_id, id),
    KEY idx_developer_invite_pending (mall_id, email, status, id),
    CONSTRAINT fk_developer_invitation_mall FOREIGN KEY (mall_id) REFERENCES ops_developer_mall (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_developer_mall_transfer (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    transfer_type VARCHAR(16) NOT NULL COMMENT 'NORMAL 正常交接或 RECOVERY 申诉交接',
    status VARCHAR(24) NOT NULL,
    from_account_id BIGINT UNSIGNED NOT NULL,
    to_account_id BIGINT UNSIGNED NOT NULL,
    evidence VARCHAR(1000) NULL COMMENT '商城归属证明说明或材料编号，仅申诉使用',
    reviewer_id BIGINT NULL,
    review_note VARCHAR(500) NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_developer_transfer_mall (mall_id, transfer_type, status, id),
    KEY idx_developer_transfer_recipient (to_account_id, id),
    KEY idx_developer_transfer_review (transfer_type, status, id),
    CONSTRAINT fk_developer_transfer_mall FOREIGN KEY (mall_id) REFERENCES ops_developer_mall (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 通过原页面提交幂等映射识别可信的历史商城申请人。存在多位候选人时保留人工核验。
INSERT INTO ops_developer_mall (mall_id, mall_name, owner_account_id)
SELECT a.mall_id, MIN(a.name), MIN(m.id)
FROM ops_mall_application a
JOIN merchant_onboarding_submission s ON s.idempotency_key = a.submission_key
     AND CONCAT('', s.applicant_id) = a.applicant_id
JOIN merchant_account m ON m.id = s.applicant_id AND m.role = 'MALL_DEVELOPER'
JOIN platform_login_identity p ON p.account_type = 'MERCHANT' AND p.account_id = m.id AND p.verified_email IS NOT NULL
WHERE a.status = 'OPENED' AND a.applicant_source = 'MERCHANT' AND a.mall_id IS NOT NULL
GROUP BY a.mall_id HAVING COUNT(DISTINCT m.id) = 1;

INSERT INTO ops_developer_mall_member (mall_id, account_id, permissions)
SELECT mall_id, owner_account_id, '' FROM ops_developer_mall;
