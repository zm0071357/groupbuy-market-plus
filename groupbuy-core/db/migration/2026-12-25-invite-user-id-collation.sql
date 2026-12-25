-- 在订单用户编号排序规则迁移后执行，使同团邀请码查询与订单用户编号使用相同的精确比较规则。
-- 保留已有邀请码、邀请人编号、字段长度和索引列。
ALTER TABLE invite
    MODIFY COLUMN invite_user_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin
        NOT NULL COMMENT '邀请人用户编号，按原始标识比较';
