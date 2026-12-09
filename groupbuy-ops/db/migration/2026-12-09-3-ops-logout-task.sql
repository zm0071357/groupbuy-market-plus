-- 先应用运营账号表与审计表迁移，再应用本脚本。回退应用时保留待处理任务以便恢复补偿。
CREATE TABLE ops_logout_task (
    task_id VARCHAR(64) NOT NULL COMMENT '会话令牌 SHA-256 去重标识',
    actor_id BIGINT NOT NULL COMMENT '请求退出的运营账号 ID',
    token_ciphertext VARBINARY(1024) NULL COMMENT 'AES-GCM 随机 nonce 与密文，完成后清除',
    next_attempt_at TIMESTAMP(3) NOT NULL COMMENT '后台可开始重试的时间',
    completed_at TIMESTAMP(3) NULL COMMENT '退出审计确认时间，空表示待执行',
    PRIMARY KEY (task_id),
    KEY idx_ops_logout_due (completed_at, next_attempt_at, task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运营会话退出补偿任务';
