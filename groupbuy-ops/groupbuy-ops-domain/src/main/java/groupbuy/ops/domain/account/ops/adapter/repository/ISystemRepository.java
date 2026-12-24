package groupbuy.ops.domain.account.ops.adapter.repository;

import groupbuy.ops.domain.account.ops.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.account.ops.model.valobj.InternalDeveloperVO;
import groupbuy.ops.domain.account.ops.model.entity.OpsUserEntity;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** 运营账号、角色授权和审计的持久化契约。 */
public interface ISystemRepository {

    /** 在持有运营管理锁的同一事务中执行业务规则和相关写入，提交或回滚后释放锁。 */
    <T> T withAdministrationLock(Supplier<T> operation);

    /** 统计所有启用的超级管理员。 */
    long countEnabledSuperAdmins();

    /** 按操作员 ID 查询账号和角色。 */
    Optional<OpsUserEntity> findUser(long userId);

    /** 按规范化的登录名查询账号和角色。 */
    Optional<OpsUserEntity> findUserByUsername(String username);

    /** 分页查询操作员，按 ID 升序。 */
    List<OpsUserEntity> listUsers(long afterId, int limit, boolean includeInternalDevelopers);

    /** 返回启用且只拥有内部开发者角色的候选负责人。 */
    List<InternalDeveloperVO> findInternalDevelopers(String query, int limit);

    /** 在管理事务内一并写入账号、角色、统一登录名和审计。 */
    OpsUserEntity createAccount(long actorId, String action, String username, String displayName,
                                String passwordHash, Set<RoleCodeEnum> roles);

    /** 更新账号状态和会话版本，同时写入审计。 */
    void changeEnabled(long actorId, OpsUserEntity updated, long expectedAuthVersion);

    /** 重置密码和会话版本，同时写入审计。 */
    void changePassword(long actorId, OpsUserEntity updated, long expectedAuthVersion);

    /** 替换角色关系并写入审计，保留当前会话版本。 */
    void changeRoles(long actorId, long userId, Set<RoleCodeEnum> roles);

    /** 查询已配置的权限目录。 */
    List<PermissionGrantVO> permissionCatalog();

    /** 查询所给角色的显式授权，按权限码去重。 */
    List<PermissionGrantVO> permissionsForRoles(Set<RoleCodeEnum> roles);

    /** 记录登录或管理动作的处理结果，入参仅包含审计所需标识。 */
    void appendAudit(long actorId, String action, String target, String outcome);

    /** 按 ID 升序分页查询审计记录。 */
    List<AuditEntryVO> listAudits(long afterId, int limit);
}
