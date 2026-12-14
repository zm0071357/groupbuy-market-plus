-- 沿用已有角色授权和权限码，更新恢复后的操作名称。
UPDATE ops_permission SET label = '查询已接入商城' WHERE code = 'config:mall:list';
UPDATE ops_permission SET label = '修改商城名称' WHERE code = 'config:mall:update';
