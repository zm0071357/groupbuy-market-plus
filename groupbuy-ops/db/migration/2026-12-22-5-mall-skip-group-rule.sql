-- 每个商城独立设置免拼机会门槛，未单独配置时使用 2 笔。
CREATE TABLE ops_mall_skip_group_rule (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    enabled BOOLEAN NOT NULL DEFAULT FALSE COMMENT '商城是否开放免拼',
    required_orders INT NOT NULL DEFAULT 2 COMMENT '获得一次免拼机会所需的有效订单数',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近配置更新时间',
    PRIMARY KEY (mall_id),
    CONSTRAINT chk_ops_mall_skip_group_rule_orders CHECK (required_orders >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
