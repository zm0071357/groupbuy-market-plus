-- 每个商城分别保存常规玩法和优惠方式范围。
CREATE TABLE ops_mall_activity_policy (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '团一团商城编号',
    play_mask TINYINT UNSIGNED NOT NULL DEFAULT 7 COMMENT '普通、阶梯、老带新的启用位',
    discount_mask TINYINT UNSIGNED NOT NULL DEFAULT 31 COMMENT '直减、满减、折扣、满折、N 元购的启用位',
    PRIMARY KEY (mall_id),
    CONSTRAINT chk_ops_mall_activity_play_mask CHECK (play_mask <= 7),
    CONSTRAINT chk_ops_mall_activity_discount_mask CHECK (discount_mask <= 31)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 清理已停用的平台玩法操作权限，保留旧授权表与审计记录供历史追溯。
START TRANSACTION;
DELETE FROM ops_role_permission WHERE permission_code = 'config:mall:gameplay';
DELETE FROM ops_permission WHERE code = 'config:mall:gameplay';
COMMIT;
