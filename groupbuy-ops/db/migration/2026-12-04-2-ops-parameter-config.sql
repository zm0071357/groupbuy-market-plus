-- 先执行系统管理迁移。启用的超级管理员自动获得全量权限。
INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order) VALUES
    ('config', NULL, '参数配置', 'DIRECTORY', 50),
    ('config:mall', 'config', '商城接入配置', 'MENU', 60),
    ('config:mall:list', 'config:mall', '查询商城接入配置', 'ACTION', 61),
    ('config:mall:update', 'config:mall', '修改商城名称和回调地址', 'ACTION', 62),
    ('config:mall:register', 'config:mall', '登记商城', 'ACTION', 63),
    ('config:mall:enable', 'config:mall', '启停商城接入', 'ACTION', 64),
    ('config:mall:rotate-credential', 'config:mall', '轮换商城凭证', 'ACTION', 65),
    ('config:dcc', 'config', '全局 DCC', 'MENU', 70),
    ('config:dcc:list', 'config:dcc', '查询全局 DCC', 'ACTION', 71),
    ('config:dcc:update', 'config:dcc', '更新全局 DCC', 'ACTION', 72);

-- 开发者和运营均可维护商城资料，DCC 向两类角色开放查询。
INSERT INTO ops_role_permission (role_code, permission_code)
SELECT r.code, p.code
FROM ops_role r
CROSS JOIN ops_permission p
WHERE r.code IN ('DEVELOPER', 'OPERATOR')
  AND p.code IN ('config', 'config:mall', 'config:mall:list', 'config:mall:update', 'config:dcc', 'config:dcc:list');
