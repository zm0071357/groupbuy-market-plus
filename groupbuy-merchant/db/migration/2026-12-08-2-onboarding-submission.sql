-- 在商家平台数据库执行。商家后端为同一页面提交保存唯一的运营幂等键。
CREATE TABLE merchant_onboarding_submission (
    applicant_id BIGINT UNSIGNED NOT NULL COMMENT '商家平台申请人账号 ID',
    submission_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '同一次页面提交的标识',
    idempotency_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '商家后端生成的运营幂等键',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (applicant_id, submission_id),
    UNIQUE KEY uk_merchant_onboarding_idempotency (idempotency_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
