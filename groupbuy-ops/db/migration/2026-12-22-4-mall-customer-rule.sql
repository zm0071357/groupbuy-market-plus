-- 每个商城保存一套老带新门槛，未设自定义门槛时应用默认 7 天、3 笔。
CREATE TABLE ops_mall_customer_rule (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    new_customer_days INT NOT NULL COMMENT '注册时长须严格小于该天数，最小为 1',
    max_completed_orders INT NOT NULL COMMENT '已完成订单数须小于等于该值，最小为 0',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近配置更新时间',
    PRIMARY KEY (mall_id),
    CONSTRAINT chk_ops_mall_customer_rule_days CHECK (new_customer_days >= 1),
    CONSTRAINT chk_ops_mall_customer_rule_orders CHECK (max_completed_orders >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
