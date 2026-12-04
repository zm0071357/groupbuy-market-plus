-- 在独立的运营服务数据库执行，表中没有预设账号或密码。
CREATE TABLE ops_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(64) NOT NULL,
    display_name VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    auth_version BIGINT NOT NULL DEFAULT 0 COMMENT '账号状态、密码和角色变化时递增，用于撤销旧会话',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_ops_user_username UNIQUE (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_role (
    code VARCHAR(32) NOT NULL,
    label VARCHAR(32) NOT NULL,
    PRIMARY KEY (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_permission (
    code VARCHAR(100) NOT NULL,
    parent_code VARCHAR(100) NULL,
    label VARCHAR(64) NOT NULL,
    permission_kind VARCHAR(16) NOT NULL COMMENT 'DIRECTORY 目录，MENU 菜单，ACTION 操作',
    sort_order INT NOT NULL,
    PRIMARY KEY (code),
    CONSTRAINT fk_ops_permission_parent FOREIGN KEY (parent_code) REFERENCES ops_permission (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_user_role (
    user_id BIGINT NOT NULL,
    role_code VARCHAR(32) NOT NULL,
    PRIMARY KEY (user_id, role_code),
    KEY idx_ops_user_role_role (role_code, user_id),
    CONSTRAINT fk_ops_user_role_user FOREIGN KEY (user_id) REFERENCES ops_user (id),
    CONSTRAINT fk_ops_user_role_role FOREIGN KEY (role_code) REFERENCES ops_role (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_role_permission (
    role_code VARCHAR(32) NOT NULL,
    permission_code VARCHAR(100) NOT NULL,
    PRIMARY KEY (role_code, permission_code),
    CONSTRAINT fk_ops_role_permission_role FOREIGN KEY (role_code) REFERENCES ops_role (code),
    CONSTRAINT fk_ops_role_permission_permission FOREIGN KEY (permission_code) REFERENCES ops_permission (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ops_audit_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    actor_id BIGINT NOT NULL COMMENT '0 表示初始化或无法识别的登录身份',
    action VARCHAR(64) NOT NULL,
    target VARCHAR(128) NOT NULL,
    outcome VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 超管角色行同时作为管理事务中的固定锁点，多实例共享同一行锁。
INSERT INTO ops_role (code, label) VALUES
    ('SUPER_ADMIN', '超级管理员'),
    ('DEVELOPER', '开发者'),
    ('OPERATOR', '运营');

-- 超级管理员读取全量权限目录。其他角色随业务功能发布再初始化对应授权。
INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order) VALUES
    ('system', NULL, '系统管理', 'DIRECTORY', 10),
    ('system:user', 'system', '用户管理', 'MENU', 20),
    ('system:user:list', 'system:user', '查询用户', 'ACTION', 21),
    ('system:user:create', 'system:user', '创建用户', 'ACTION', 22),
    ('system:user:enable', 'system:user', '启用或停用用户', 'ACTION', 23),
    ('system:user:reset-password', 'system:user', '重置密码', 'ACTION', 24),
    ('system:user:assign-role', 'system:user', '分配角色', 'ACTION', 25),
    ('system:role', 'system', '角色管理', 'MENU', 30),
    ('system:role:list', 'system:role', '查询角色', 'ACTION', 31),
    ('system:audit', 'system', '审计日志', 'MENU', 40),
    ('system:audit:list', 'system:audit', '查询审计日志', 'ACTION', 41);
