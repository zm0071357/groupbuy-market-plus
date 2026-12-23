-- 参与次数和订单查询按原始用户编号比较，与应用层字符串比较一致。
-- 执行前记录目标库的现有列排序规则，用于回滚。保留历史值、列长度和索引列。
ALTER TABLE group_buy_team_order
    MODIFY COLUMN user_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin
        NOT NULL COMMENT '下单用户编号，按原始标识比较';
