package groupbuy.ops.cases.system.impl;

import groupbuy.ops.cases.mall.MallOnboardingCase;
import groupbuy.ops.cases.system.IOpsSystemCase;
import groupbuy.ops.domain.identity.adapter.repository.PlatformLoginRepository;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity.AccountType;
import groupbuy.ops.domain.system.model.valobj.AuditEntry;
import groupbuy.ops.domain.system.model.valobj.PermissionGrant;
import groupbuy.ops.domain.system.model.valobj.RoleCode;
import groupbuy.ops.domain.system.model.valobj.SessionIdentity;
import groupbuy.ops.domain.system.model.valobj.UserSummary;
import groupbuy.ops.domain.system.adapter.port.SessionPort;
import groupbuy.ops.domain.system.service.ISystemManagementService;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/** 编排运营会话与系统管理操作。 */
@Service
public class OpsSystemCaseImpl implements IOpsSystemCase {
    @Resource
    private ISystemManagementService system;

    @Resource
    private SessionPort sessions;

    @Resource
    private PlatformLoginRepository loginIdentities;

    @Override
    public Login login(String username, String password) {
        return openSession(system.login(username, password));
    }

    @Override
    public Login loginWithVerifiedEmail(long userId) {
        return openSession(system.loginWithVerifiedEmail(userId));
    }

    private Login openSession(SessionIdentity identity) {
        SessionAccount account = sessionAccount(identity);
        String token = sessions.issue(identity.id(), identity.authVersion());
        try {
            system.recordLoginSuccess(identity);
        } catch (RuntimeException failure) {
            // 审计失败时不把新签发的令牌留作有效会话。
            revokePreservingFailure(token, failure);
            throw failure;
        }
        return new Login(token, account.user(), account.verifiedEmail());
    }

    @Override
    @Transactional(readOnly = true)
    public SessionIdentity current(String token) {
        SessionIdentity identity = identify(token);
        sessions.touch(token);
        return identity;
    }

    @Override
    public SessionIdentity sessionView(SessionIdentity actor) {
        Set<String> onboardingPermissions = actor.permissions().stream().anyMatch(grant -> MallOnboardingCase.LIST.equals(grant.code()))
                ? Set.of(MallOnboardingCase.DIRECTORY, MallOnboardingCase.MENU, MallOnboardingCase.LIST,
                        MallOnboardingCase.REVIEW, MallOnboardingCase.OPEN) : Set.of();
        List<PermissionGrant> visiblePermissions = actor.permissions().stream()
                .filter(permission -> "system".equals(permission.code()) || permission.code().startsWith("system:")
                        || onboardingPermissions.contains(permission.code()))
                .toList();
        return new SessionIdentity(actor.id(), actor.username(), actor.displayName(), actor.authVersion(),
                actor.roles(), visiblePermissions);
    }

    @Override
    public SessionAccount sessionAccount(SessionIdentity actor) {
        String email = loginIdentities.findByAccount(AccountType.OPERATOR, actor.id())
                .map(PlatformLoginIdentity::verifiedEmail).orElse(null);
        return new SessionAccount(sessionView(actor), email);
    }

    @Override
    public void logout(String token, SessionIdentity actor) {
        sessions.revoke(token);
        system.logout(actor.id());
    }

    @Override
    @Transactional
    public void bootstrap(String username, String password) {
        system.bootstrap(username, password).ifPresent(this::reserveLoginName);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserSummary> users(SessionIdentity actor, long afterId, int limit) {
        actor.requirePermission("system:user:list");
        return system.listUsers(afterId, limit);
    }

    @Override
    @Transactional
    public UserSummary create(SessionIdentity actor, String username, String displayName, String password, Set<RoleCode> roles) {
        actor.requirePermission("system:user:create");
        actor.requirePermission("system:user:assign-role");
        UserSummary user = system.createUser(actor, username, displayName, password, roles);
        reserveLoginName(user);
        return user;
    }

    @Override
    @Transactional
    public void setEnabled(SessionIdentity actor, long userId, boolean enabled) {
        actor.requirePermission("system:user:enable");
        system.setEnabled(actor, userId, enabled);
    }

    @Override
    @Transactional
    public void resetPassword(SessionIdentity actor, long userId, String password) {
        actor.requirePermission("system:user:reset-password");
        system.resetPassword(actor, userId, password);
    }

    @Override
    @Transactional
    public void assignRoles(SessionIdentity actor, long userId, Set<RoleCode> roles) {
        actor.requirePermission("system:user:assign-role");
        system.assignRoles(actor, userId, roles);
    }

    @Override
    public List<RoleCode> roles(SessionIdentity actor) {
        actor.requirePermission("system:role:list");
        return system.listRoles();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionGrant> permissions(SessionIdentity actor) {
        actor.requirePermission("system:role:list");
        return system.listPermissions(actor);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEntry> auditLogs(SessionIdentity actor, long afterId, int limit) {
        actor.requirePermission("system:audit:list");
        return system.listAudits(afterId, limit);
    }

    private SessionIdentity identify(String token) {
        if (token == null || token.isBlank()) {
            throw new OpsException(OpsError.UNAUTHENTICATED);
        }
        SessionPort.SessionRef session = sessions.find(token)
                .orElseThrow(() -> new OpsException(OpsError.UNAUTHENTICATED));
        try {
            return system.session(session.userId(), session.authVersion());
        } catch (OpsException failure) {
            if (failure.getError() == OpsError.UNAUTHENTICATED) {
                revokePreservingFailure(token, failure);
            }
            throw failure;
        }
    }

    private void reserveLoginName(UserSummary user) {
        // 登录名冲突时，账号、角色和审计随用例事务一并回滚。
        if (!loginIdentities.reserveUsername(AccountType.OPERATOR, user.id(), user.username())) {
            throw new OpsException(OpsError.CONFLICT, "登录名已存在");
        }
    }

    private void revokePreservingFailure(String token, RuntimeException failure) {
        try {
            sessions.revoke(token);
        } catch (RuntimeException revokeFailure) {
            failure.addSuppressed(revokeFailure);
        }
    }
}
