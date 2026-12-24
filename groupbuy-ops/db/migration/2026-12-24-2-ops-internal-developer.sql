-- 在内部平台访问权限迁移后执行。管理员通过用户管理按需分配该专属角色。
INSERT INTO ops_role (code, label) VALUES ('INTERNAL_DEVELOPER', '内部开发者');
INSERT INTO ops_role_permission (role_code, permission_code) VALUES
    ('INTERNAL_DEVELOPER', 'platform:internal:access'),
    ('INTERNAL_DEVELOPER', 'config:mall'),
    ('INTERNAL_DEVELOPER', 'config:mall:list'),
    ('INTERNAL_DEVELOPER', 'config:mall:update');
