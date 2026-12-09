package groupbuy.ops.cases.system;

import groupbuy.ops.domain.system.model.valobj.AuditEntry;
import groupbuy.ops.domain.system.model.valobj.PermissionGrant;
import groupbuy.ops.domain.system.model.valobj.RoleCode;
import groupbuy.ops.domain.system.model.valobj.SessionIdentity;
import groupbuy.ops.domain.system.model.valobj.UserSummary;

import java.util.List;
import java.util.Set;

/** 运营账号、会话、用户管理及预置权限的用例接口。 */
public interface IOpsSystemCase {

    /** 验证凭据并签发会话。 */
    Login login(String username, String password);

    /** 为已完成邮箱认证的操作员签发普通运营会话。 */
    Login loginWithVerifiedEmail(long userId);

    /** 验证会话并返回当前操作员及其最新授权。 */
    SessionIdentity current(String token);

    /** 返回当前批次对外开放的权限及菜单视图。 */
    SessionIdentity sessionView(SessionIdentity actor);

    /** 返回权限视图及账号已验证邮箱。 */
    SessionAccount sessionAccount(SessionIdentity actor);

    /** 结束指定会话并记录退出。 */
    void logout(String token, SessionIdentity actor);

    /** 仅部署时初始化首个超级管理员。 */
    void bootstrap(String username, String password);

    /** 按账号 ID 分页查询操作员。 */
    List<UserSummary> users(SessionIdentity actor, long afterId, int limit);

    /** 创建运营账号并分配内置角色。 */
    UserSummary create(SessionIdentity actor, String username, String displayName, String password, Set<RoleCode> roles);

    /** 调整账号启用状态。 */
    void setEnabled(SessionIdentity actor, long userId, boolean enabled);

    /** 管理员重置密码。 */
    void resetPassword(SessionIdentity actor, long userId, String password);

    /** 替换指定账号的角色集合。 */
    void assignRoles(SessionIdentity actor, long userId, Set<RoleCode> roles);

    /** 查询预置角色。 */
    List<RoleCode> roles(SessionIdentity actor);

    /** 查询角色管理入口可展示的权限目录。 */
    List<PermissionGrant> permissions(SessionIdentity actor);

    /** 按审计记录 ID 分页查询。 */
    List<AuditEntry> auditLogs(SessionIdentity actor, long afterId, int limit);

    /** 令牌只在登录成功时返回。 */
    record Login(String token, SessionIdentity user, String verifiedEmail) {
        @Override
        public String toString() {
            return "Login[userId=" + user.id() + "]";
        }
    }

    /** 已验证会话在账号页的视图。 */
    record SessionAccount(SessionIdentity user, String verifiedEmail) {
    }

}
