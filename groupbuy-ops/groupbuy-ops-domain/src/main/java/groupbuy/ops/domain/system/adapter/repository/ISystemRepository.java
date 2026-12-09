package groupbuy.ops.domain.system.adapter.repository;

import groupbuy.ops.domain.system.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.system.model.entity.OpsUserEntity;
import groupbuy.ops.domain.system.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 运营账号、角色授权和审计的持久化契约。 */
public interface ISystemRepository {

    /** 串行化账号管理写入，锁必须保持至事务提交。 */
    void lockAdministration();

    /** 统计所有启用的超级管理员。 */
    long countEnabledSuperAdmins();

    /** 按操作员 ID 查询账号和角色。 */
    Optional<OpsUserEntity> findUser(long userId);

    /** 按规范化的登录名查询账号和角色。 */
    Optional<OpsUserEntity> findUserByUsername(String username);

    /** 分页查询操作员，按 ID 升序。 */
    List<OpsUserEntity> listUsers(long afterId, int limit);

    /** 创建启用的账号，返回数据库生成的 ID。 */
    long insertUser(String username, String displayName, String passwordHash);

    /** 修改账号启用状态并使旧授权版本失效。 */
    void updateEnabled(OpsUserEntity updated, long expectedAuthVersion);

    /** 重置密码并使旧授权版本失效。 */
    void updatePassword(OpsUserEntity updated, long expectedAuthVersion);

    /** 原子替换角色关系，保留当前会话版本。 */
    void replaceRoles(long userId, Set<RoleCodeEnum> roles);

    /** 查询已配置的权限目录。 */
    List<PermissionGrantVO> permissionCatalog();

    /** 查询所给角色的显式授权，按权限码去重。 */
    List<PermissionGrantVO> permissionsForRoles(Set<RoleCodeEnum> roles);

    /** 记录登录或管理动作的处理结果，入参仅包含审计所需标识。 */
    void appendAudit(long actorId, String action, String target, String outcome);

    /** 按 ID 升序分页查询审计记录。 */
    List<AuditEntryVO> listAudits(long afterId, int limit);
}
