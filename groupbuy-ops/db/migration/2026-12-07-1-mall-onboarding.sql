-- 商城申请与实际接入配置独立。申请人可补交同一申请，核心登记标识在补交时保持稳定。
CREATE TABLE ops_mall_application (
    id BIGINT NOT NULL AUTO_INCREMENT,
    registration_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    applicant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(100) NOT NULL,
    callback_url VARCHAR(2048) NOT NULL,
    contact_name VARCHAR(100) NOT NULL,
    contact_info VARCHAR(200) NOT NULL,
    status VARCHAR(20) NOT NULL,
    rejection_reason VARCHAR(500),
    commission_passed BOOLEAN NOT NULL DEFAULT FALSE,
    commission_note VARCHAR(500),
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ops_mall_application_registration (registration_id),
    UNIQUE KEY uk_ops_mall_application_applicant (mall_id, applicant_id),
    KEY idx_ops_mall_application_status_page (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
