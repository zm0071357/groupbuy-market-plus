-- 共享 MySQL 8。先升级数据库，再升级 Core 与 OPS，最后发布前端。
-- 仅外部商城使用的模拟回调地址，绝不能作为开团结果目标的默认值。
ALTER TABLE group_buy_mall ADD COLUMN diagnostic_url VARCHAR(1024) NULL COMMENT '经批准的专用联调通知地址';

-- 用商城与组队编号定位整团投递状态，不扫描其他商城的通知任务。
ALTER TABLE notify_task ADD INDEX idx_notify_mall_team (mall_id,team_id,id);

-- 禁止持久化请求正文、响应正文、用户、会话、凭证、签名、地址和错误原文。
CREATE TABLE developer_call_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    kind VARCHAR(12) NOT NULL COMMENT 'API、SERVICE、NOTIFY',
    operation VARCHAR(48) NOT NULL,
    request_id CHAR(36) CHARACTER SET ascii NOT NULL,
    related_id CHAR(36) CHARACTER SET ascii NULL COMMENT '试算请求或上游调用编号',
    test_mode TINYINT(1) NOT NULL DEFAULT 0,
    config_revision BIGINT NULL COMMENT '联调时使用的商城服务版本',
    succeeded TINYINT(1) NOT NULL,
    code VARCHAR(64) NOT NULL,
    http_status INT NULL,
    elapsed_ms INT NOT NULL,
    attempt INT NULL,
    out_trade_no VARCHAR(64) COLLATE utf8mb4_bin NULL,
    order_id VARCHAR(64) COLLATE utf8mb4_bin NULL,
    team_id VARCHAR(64) COLLATE utf8mb4_bin NULL,
    event_id VARCHAR(128) COLLATE utf8mb4_bin NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_dev_calls_kind (mall_id,kind,id),
    KEY idx_dev_calls_order (mall_id,out_trade_no,id),
    KEY idx_dev_calls_internal (mall_id,order_id,id),
    KEY idx_dev_calls_team (mall_id,team_id,id),
    KEY idx_dev_calls_event (mall_id,event_id,id),
    KEY idx_dev_calls_request (mall_id,request_id),
    KEY idx_dev_calls_related (mall_id,related_id),
    KEY idx_dev_calls_expire (created_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
