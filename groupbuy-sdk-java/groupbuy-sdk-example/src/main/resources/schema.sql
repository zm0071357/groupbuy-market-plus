-- 仅最小示例使用。商城正式接入可复用自己的收件箱和可靠任务机制。
CREATE TABLE IF NOT EXISTS example_orders (
    mall_id VARCHAR(32), shop_id VARCHAR(256) NOT NULL, team_id VARCHAR(32) NOT NULL,
    order_no VARCHAR(64), order_state VARCHAR(20) NOT NULL, amount DECIMAL(15,2) NOT NULL,
    PRIMARY KEY (mall_id,order_no)
);
CREATE TABLE IF NOT EXISTS example_receipt (
    mall_id VARCHAR(32), event_id VARCHAR(128), shop_id VARCHAR(256) NOT NULL,
    team_id VARCHAR(32) NOT NULL, event_type VARCHAR(32) NOT NULL, digest CHAR(64) NOT NULL,
    received_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL, PRIMARY KEY(mall_id,event_id)
);
CREATE TABLE IF NOT EXISTS example_action (
    mall_id VARCHAR(32), event_id VARCHAR(128), order_no VARCHAR(64), action_name VARCHAR(32) NOT NULL,
    completed BOOLEAN DEFAULT FALSE NOT NULL, attempts INT DEFAULT 0 NOT NULL,
    next_attempt TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL, last_error VARCHAR(64),
    PRIMARY KEY(mall_id,event_id,order_no)
);
-- 模拟履约和支付系统的业务防重键，与事件编号独立。
CREATE TABLE IF NOT EXISTS example_effect (
    mall_id VARCHAR(32), order_no VARCHAR(64), effect VARCHAR(32), amount DECIMAL(15,2),
    PRIMARY KEY(mall_id,order_no,effect)
);
