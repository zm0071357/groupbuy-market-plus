-- 在历史入驻表及审计表之后执行，原申请编号、商城编号与核心登记标识保留。
ALTER TABLE ops_mall_application
    MODIFY COLUMN mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin;
-- 历史申请人标识保留在独立来源，避免与新商家账号碰撞。
ALTER TABLE ops_mall_application
    ADD COLUMN applicant_source VARCHAR(16) NOT NULL DEFAULT 'LEGACY';
ALTER TABLE ops_mall_application
    ADD COLUMN submission_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin;
ALTER TABLE ops_mall_application
    ADD COLUMN submission_fingerprint CHAR(64) CHARACTER SET ascii COLLATE ascii_bin;
ALTER TABLE ops_mall_application
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ops_mall_application
    ADD COLUMN callback_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ops_mall_application
    ADD COLUMN commission_callback_version BIGINT DEFAULT NULL;
ALTER TABLE ops_mall_application
    ADD COLUMN opening_callback_version BIGINT DEFAULT NULL;
ALTER TABLE ops_mall_application
    ADD CONSTRAINT uk_ops_mall_application_submission UNIQUE (applicant_source, applicant_id, submission_key);
CREATE INDEX idx_ops_mall_application_owner_page ON ops_mall_application (applicant_source, applicant_id, id);

-- 历史联调沿用当前地址。已有开通开始或结果不明的记录时，后续失败也无法确认更早的登记结果。
UPDATE ops_mall_application SET commission_callback_version = 0
WHERE commission_note IS NOT NULL OR commission_passed = TRUE;
UPDATE ops_mall_application a SET opening_callback_version = 0
WHERE a.status = 'PENDING_OPEN' AND a.commission_passed = TRUE
  AND EXISTS (SELECT 1 FROM ops_audit_log h
              WHERE h.action = 'OPEN_MALL_APPLICATION' AND h.target = CONCAT('', a.id)
                AND h.outcome IN ('STARTED', 'UNKNOWN'));

CREATE TABLE ops_mall_application_review (
    application_id BIGINT NOT NULL,
    application_version BIGINT NOT NULL,
    reviewer_id BIGINT,
    decision VARCHAR(20) NOT NULL,
    reason VARCHAR(500),
    reviewed_at DATETIME(3) NOT NULL,
    PRIMARY KEY (application_id, application_version),
    CONSTRAINT fk_ops_mall_application_review FOREIGN KEY (application_id) REFERENCES ops_mall_application (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 保存尚可追溯的历史驳回原因。更早的审核动作仍可通过运营审计查询。
INSERT INTO ops_mall_application_review
    (application_id, application_version, reviewer_id, decision, reason, reviewed_at)
SELECT a.id, a.version,
       (SELECT h.actor_id FROM ops_audit_log h
        WHERE h.action = 'REJECT_MALL_APPLICATION' AND h.target = CONCAT('', a.id) AND h.outcome = 'SUCCESS'
        ORDER BY h.id DESC LIMIT 1), 'REJECTED', a.rejection_reason, a.updated_at
FROM ops_mall_application a WHERE a.status = 'REJECTED';
