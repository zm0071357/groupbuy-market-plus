ALTER TABLE group_buy_team
    MODIFY COLUMN end_time DATETIME(3) NOT NULL COMMENT '组队售卖截止时间',
    ADD COLUMN payment_report_deadline DATETIME(3) NULL COMMENT '支付补报截止时间，进入补报阶段后固定',
    ADD INDEX idx_team_payment_report (status, payment_report_deadline, end_time);

-- 已存在的在途团从所属活动和单团截止时间中取较早者。
UPDATE group_buy_team t
JOIN activity a ON a.activity_id = t.activity_id AND a.mall_id = t.mall_id AND a.merchant_id = t.merchant_id
SET t.end_time = a.end_time
WHERE t.status = 0 AND a.end_time < t.end_time;

CREATE TABLE group_buy_payment_window_config (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    effective_at DATETIME(3) NOT NULL COMMENT '配置生效时间',
    window_seconds INT NOT NULL COMMENT '支付补报窗口长度，单位为秒',
    KEY idx_payment_window_effective (effective_at, id)
) ENGINE=InnoDB;
