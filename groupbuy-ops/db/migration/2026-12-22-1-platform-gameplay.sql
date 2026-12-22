-- 同批升级 OPS 和核心服务前执行。已有商城首次读写时按所有玩法开放处理。
CREATE TABLE ops_mall_gameplay_policy (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '正式商城编号',
    allowed_mask TINYINT UNSIGNED NOT NULL DEFAULT 15 COMMENT '普通=1、阶梯=2、老带新=4、免拼=8，0 表示均关闭',
    PRIMARY KEY (mall_id),
    CONSTRAINT chk_ops_mall_gameplay_policy_mask CHECK (allowed_mask BETWEEN 0 AND 15)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台按商城授权的拼团玩法';

INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order)
VALUES ('config:mall:gameplay', 'config:mall', '商城玩法授权', 'ACTION', 66);

INSERT INTO ops_role_permission (role_code, permission_code)
VALUES ('OPERATOR', 'config:mall:gameplay');

-- 平台运营只查询指定商城的最新玩法变更，按动作和目标定位最新审计。
CREATE INDEX idx_ops_audit_action_target ON ops_audit_log (action, target, id);
