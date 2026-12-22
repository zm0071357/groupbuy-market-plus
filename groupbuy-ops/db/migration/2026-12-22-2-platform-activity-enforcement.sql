-- 已有库按日期顺序执行。回退应用时保留已确认下架和审计；回退前核对所有下架任务完成。
CREATE TABLE ops_activity_takedown (
    target_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '日常活动或大促商品',
    target_id VARCHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '日常排期编号或大促报名编号',
    campaign_id BIGINT NULL COMMENT '大促编号，日常活动为空',
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '商城编号',
    merchant_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL COMMENT '商城侧店铺编号',
    sku_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NULL COMMENT '同一场大促禁止该店铺该 SKU 再次报名或获批',
    actor_id BIGINT NOT NULL COMMENT '发起平台运营账号',
    reason VARCHAR(500) NOT NULL COMMENT '违规处置原因，仅平台监管可见',
    requested_at DATETIME(3) NOT NULL COMMENT '下架决定持久化时间',
    completed_at DATETIME(3) NULL COMMENT '核心已确认关停并完成状态写回的时间',
    next_attempt_at DATETIME(3) NULL COMMENT '下次重试或领取租约截止时间',
    PRIMARY KEY (target_type, target_id),
    KEY idx_ops_activity_takedown_sku (mall_id, merchant_id, campaign_id, sku_id),
    KEY idx_ops_activity_takedown_due (next_attempt_at, target_type, target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台违规下架决定和执行记录';

INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order)
VALUES ('activity:enforcement', NULL, '活动监管', 'MENU', 100);

INSERT INTO ops_role_permission (role_code, permission_code)
VALUES ('SUPER_ADMIN', 'activity:enforcement'), ('OPERATOR', 'activity:enforcement');
