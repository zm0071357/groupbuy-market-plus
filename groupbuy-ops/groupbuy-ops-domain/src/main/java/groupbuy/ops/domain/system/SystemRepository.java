package groupbuy.ops.domain.system;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** 系统管理持久化端口，负责账号、权限与审计数据的事务边界。 */
public interface SystemRepository {
    /** 在同一事务内执行账号管理写入，异常时回滚。 */
    <T> T writeInTransaction(Supplier<T> operation);

    /** 在同一只读事务内查询账号、角色或权限。 */
    <T> T readInTransaction(Supplier<T> operation);

    /** 串行化账号管理写入，锁必须保持至事务提交。 */
    void lockAdministration();

    /** 统计所有启用的超级管理员。 */
    long countEnabledSuperAdmins();

    /** 按操作员 ID 查询账号和角色。 */
    Optional<OpsUser> findUser(long userId);

    /** 按规范化的登录名查询账号和角色。 */
    Optional<OpsUser> findUserByUsername(String username);

    /** 分页查询操作员，按 ID 升序。 */
    List<OpsUser> listUsers(long afterId, int limit);

    /** 创建启用的账号，返回数据库生成的 ID。 */
    long insertUser(String username, String displayName, String passwordHash);

    /** 修改账号启用状态并使旧授权版本失效。 */
    void updateEnabled(long userId, boolean enabled);

    /** 重置密码并使旧授权版本失效。 */
    void updatePassword(long userId, String passwordHash);

    /** 原子替换角色关系并使旧授权版本失效。 */
    void replaceRoles(long userId, Set<RoleCode> roles);

    /** 查询用户当前拥有的目录、菜单和操作。 */
    List<PermissionGrant> permissions(long userId);

    /** 记录登录或管理动作的处理结果，入参仅包含审计所需标识。 */
    void appendAudit(long actorId, String action, String target, String outcome);

    /** 按 ID 升序分页查询审计记录。 */
    List<AuditEntry> listAudits(long afterId, int limit);
}
