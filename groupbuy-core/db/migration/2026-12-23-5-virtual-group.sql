-- 应用后再升级拼团核心。已有组队保留原成团规则。
ALTER TABLE group_buy_team
    ADD COLUMN minimum_real_paid_count INT NULL COMMENT '开团时生效的最低真实付款人数，空值表示关闭',
    ADD COLUMN virtual_completed TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否曾虚拟成团',
    ADD COLUMN virtual_completed_count INT NOT NULL DEFAULT 0 COMMENT '虚拟成团时补足人数',
    ADD COLUMN virtual_completion_blocked TINYINT(1) NOT NULL DEFAULT 0 COMMENT '平台违规下架后禁止虚拟成团';
