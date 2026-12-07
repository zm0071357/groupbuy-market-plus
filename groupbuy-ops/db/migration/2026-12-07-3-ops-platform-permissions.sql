INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order) VALUES
    ('workbench', NULL, '工作台', 'DIRECTORY', 75),
    ('workbench:dashboard', 'workbench', '运营概览', 'MENU', 76),
    ('onboarding', NULL, '商城接入', 'DIRECTORY', 80),
    ('onboarding:application', 'onboarding', '入驻申请', 'MENU', 81),
    ('onboarding:application:list', 'onboarding:application', '查看入驻申请', 'ACTION', 82),
    ('onboarding:application:review', 'onboarding:application', '审核入驻申请', 'ACTION', 83),
    ('onboarding:application:commission', 'onboarding:application', '开通商城', 'ACTION', 84),
    ('campaign', NULL, '活动运营', 'DIRECTORY', 90),
    ('campaign:activity', 'campaign', '平台大促', 'MENU', 91),
    ('campaign:list', 'campaign:activity', '查看平台大促', 'ACTION', 92),
    ('campaign:write', 'campaign:activity', '配置与发布平台大促', 'ACTION', 93),
    ('campaign:submission', 'campaign', '商品报名审核', 'MENU', 94),
    ('campaign:review', 'campaign:submission', '审核报名商品', 'ACTION', 95);

UPDATE ops_permission SET parent_code = 'onboarding', label = '已接入商城' WHERE code = 'config:mall';

INSERT INTO ops_role_permission (role_code, permission_code)
SELECT 'OPERATOR', code FROM ops_permission WHERE code IN
    ('workbench', 'workbench:dashboard', 'onboarding', 'onboarding:application', 'onboarding:application:list', 'onboarding:application:review',
     'campaign', 'campaign:activity', 'campaign:list', 'campaign:write', 'campaign:submission', 'campaign:review');

INSERT INTO ops_role_permission (role_code, permission_code) VALUES ('DEVELOPER', 'onboarding');
