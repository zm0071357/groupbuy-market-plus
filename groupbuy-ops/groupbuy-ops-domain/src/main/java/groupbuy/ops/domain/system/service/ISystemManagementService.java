package groupbuy.ops.domain.system.service;

import groupbuy.ops.domain.system.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.system.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.system.model.valobj.UserSummaryVO;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 运营身份、用户管理及授权查询的领域能力。 */
public interface ISystemManagementService {

    /** 校验本地账号，记录失败的认证并返回权限和会话版本。 */
    SessionIdentityVO login(String username, String password);

    /** 邮箱验证成功后读取启用账号及当前权限。 */
    SessionIdentityVO loginWithVerifiedEmail(long userId);

    /** 会话签发成功后记录登录审计。 */
    void recordLoginSuccess(SessionIdentityVO identity);

    /** 验证账号和会话版本后，查询该用户当前的角色和权限。 */
    SessionIdentityVO session(long userId, long authVersion);

    /** 记录操作员主动退出。 */
    void logout(long actorId);

    /** 有权的操作员以 ID 为游标查询账号，每次最多返回 100 条。 */
    List<UserSummaryVO> listUsers(SessionIdentityVO actor, long afterId, int limit);

    /** 创建本地账号并分配预置角色，存储单向密码摘要。 */
    UserSummaryVO createUser(SessionIdentityVO actor, String username, String displayName, String password, Set<RoleCodeEnum> roles);

    /** 启用或停用账号，始终保留至少一个可登录的超级管理员。 */
    void setEnabled(SessionIdentityVO actor, long userId, boolean enabled);

    /** 替换已有角色，后续请求按新授权判断。 */
    void assignRoles(SessionIdentityVO actor, long userId, Set<RoleCodeEnum> roles);

    /** 管理员重置账号密码并使既有会话失效。 */
    void resetPassword(SessionIdentityVO actor, long userId, String password);

    /** 使用部署侧提供的账号初始化超级管理员；已有启用超管或未配置时返回空。 */
    Optional<UserSummaryVO> bootstrap(String username, String password);

    /** 有权的操作员查询系统预置角色。 */
    List<RoleCodeEnum> listRoles(SessionIdentityVO actor);

    /** 查询角色管理入口可展示的权限目录。 */
    List<PermissionGrantVO> listPermissions(SessionIdentityVO actor);

    /** 有权的操作员以审计 ID 为游标查询登录及管理记录。 */
    List<AuditEntryVO> listAudits(SessionIdentityVO actor, long afterId, int limit);
}
