-- 已有超级管理员通过现有角色规则获得新权限，普通角色按需另行授权。
INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order)
VALUES ('platform:internal:access', 'config:mall', '访问内部平台', 'ACTION', 66);
