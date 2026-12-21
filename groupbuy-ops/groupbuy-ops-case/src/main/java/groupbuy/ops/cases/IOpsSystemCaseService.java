package groupbuy.ops.cases;

import groupbuy.ops.domain.account.ops.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.account.ops.model.valobj.UserSummaryVO;

import java.util.List;
import java.util.Set;

/** 运营账号、会话、用户管理及预置权限的用例接口。 */
public interface IOpsSystemCaseService {

    /** 验证凭据并签发会话。 */
    Login login(String username, String password);

    /** 为已完成邮箱认证的操作员签发普通运营会话。 */
    Login loginWithVerifiedEmail(long userId);

    /** 验证会话并返回当前操作员及其最新授权。 */
    SessionIdentityVO current(String token);

    /** 返回当前批次对外开放的权限及菜单视图。 */
    SessionIdentityVO sessionView(SessionIdentityVO actor);

    /** 返回权限视图及账号已验证邮箱。 */
    SessionAccount sessionAccount(SessionIdentityVO actor);

    /** 结束指定会话并记录退出。 */
    void logout(String token, SessionIdentityVO actor);

    /** 仅部署时初始化首个超级管理员。 */
    void bootstrap(String username, String password);

    /** 按账号 ID 分页查询操作员。 */
    List<UserSummaryVO> users(SessionIdentityVO actor, long afterId, int limit);

    /** 创建运营账号并分配内置角色。 */
    UserSummaryVO create(SessionIdentityVO actor, String username, String displayName, String password, Set<RoleCodeEnum> roles);

    /** 调整账号启用状态。 */
    void setEnabled(SessionIdentityVO actor, long userId, boolean enabled);

    /** 管理员重置密码。 */
    void resetPassword(SessionIdentityVO actor, long userId, String password);

    /** 替换指定账号的角色集合。 */
    void assignRoles(SessionIdentityVO actor, long userId, Set<RoleCodeEnum> roles);

    /** 查询预置角色。 */
    List<RoleCodeEnum> roles(SessionIdentityVO actor);

    /** 查询角色管理入口可展示的权限目录。 */
    List<PermissionGrantVO> permissions(SessionIdentityVO actor);

    /** 按审计记录 ID 分页查询。 */
    List<AuditEntryVO> auditLogs(SessionIdentityVO actor, long afterId, int limit);

    /** 令牌只在登录成功时返回。 */
    record Login(String token, SessionIdentityVO user, String verifiedEmail) {
        @Override
        public String toString() {
            return "Login[userId=" + user.id() + "]";
        }
    }

    /** 已验证会话在账号页的视图。 */
    record SessionAccount(SessionIdentityVO user, String verifiedEmail) {
    }

}
