-- 入驻申请标识随商城登记持久化。已有商城继续允许空值，避免把同商城标识误认作同一申请。
ALTER TABLE group_buy_mall
    ADD COLUMN onboarding_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '运营入驻申请登记标识',
    ADD UNIQUE KEY uk_group_buy_mall_onboarding (onboarding_id);
