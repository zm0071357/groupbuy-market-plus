package groupbuy.ops.cases.system;

import groupbuy.ops.cases.mall.MallOnboardingCaseService;
import groupbuy.ops.cases.IOpsSystemCaseService;
import groupbuy.ops.domain.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentityVO;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.domain.system.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.system.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.system.model.valobj.UserSummaryVO;
import groupbuy.ops.domain.system.adapter.port.IOpsSessionPort;
import groupbuy.ops.domain.system.service.ISystemManagementService;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/** 编排运营会话与系统管理操作。 */
@Service
public class OpsSystemCaseService implements IOpsSystemCaseService {
    @Resource
    private ISystemManagementService system;

    @Resource
    private IOpsSessionPort sessions;

    @Resource
    private IPlatformLoginRepository loginIdentities;

    @Override
    public Login login(String username, String password) {
        return openSession(system.login(username, password));
    }

    @Override
    public Login loginWithVerifiedEmail(long userId) {
        return openSession(system.loginWithVerifiedEmail(userId));
    }

    private Login openSession(SessionIdentityVO identity) {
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
    public SessionIdentityVO current(String token) {
        SessionIdentityVO identity = identify(token);
        sessions.touch(token);
        return identity;
    }

    @Override
    public SessionIdentityVO sessionView(SessionIdentityVO actor) {
        Set<String> onboardingPermissions = actor.permissions().stream().anyMatch(grant -> MallOnboardingCaseService.LIST.equals(grant.code()))
                ? Set.of(MallOnboardingCaseService.DIRECTORY, MallOnboardingCaseService.MENU, MallOnboardingCaseService.LIST,
                        MallOnboardingCaseService.REVIEW, MallOnboardingCaseService.OPEN) : Set.of();
        List<PermissionGrantVO> visiblePermissions = actor.permissions().stream()
                .filter(permission -> "system".equals(permission.code()) || permission.code().startsWith("system:")
                        || onboardingPermissions.contains(permission.code()))
                .toList();
        return new SessionIdentityVO(actor.id(), actor.username(), actor.displayName(), actor.authVersion(),
                actor.roles(), visiblePermissions);
    }

    @Override
    public SessionAccount sessionAccount(SessionIdentityVO actor) {
        String email = loginIdentities.findByAccount(AccountTypeEnum.OPERATOR, actor.id())
                .map(PlatformLoginIdentityVO::verifiedEmail).orElse(null);
        return new SessionAccount(sessionView(actor), email);
    }

    @Override
    public void logout(String token, SessionIdentityVO actor) {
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
    public List<UserSummaryVO> users(SessionIdentityVO actor, long afterId, int limit) {
        actor.requirePermission("system:user:list");
        return system.listUsers(afterId, limit);
    }

    @Override
    @Transactional
    public UserSummaryVO create(SessionIdentityVO actor, String username, String displayName, String password, Set<RoleCodeEnum> roles) {
        actor.requirePermission("system:user:create");
        actor.requirePermission("system:user:assign-role");
        UserSummaryVO user = system.createUser(actor, username, displayName, password, roles);
        reserveLoginName(user);
        return user;
    }

    @Override
    @Transactional
    public void setEnabled(SessionIdentityVO actor, long userId, boolean enabled) {
        actor.requirePermission("system:user:enable");
        system.setEnabled(actor, userId, enabled);
    }

    @Override
    @Transactional
    public void resetPassword(SessionIdentityVO actor, long userId, String password) {
        actor.requirePermission("system:user:reset-password");
        system.resetPassword(actor, userId, password);
    }

    @Override
    @Transactional
    public void assignRoles(SessionIdentityVO actor, long userId, Set<RoleCodeEnum> roles) {
        actor.requirePermission("system:user:assign-role");
        system.assignRoles(actor, userId, roles);
    }

    @Override
    public List<RoleCodeEnum> roles(SessionIdentityVO actor) {
        actor.requirePermission("system:role:list");
        return system.listRoles();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionGrantVO> permissions(SessionIdentityVO actor) {
        actor.requirePermission("system:role:list");
        return system.listPermissions(actor);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEntryVO> auditLogs(SessionIdentityVO actor, long afterId, int limit) {
        actor.requirePermission("system:audit:list");
        return system.listAudits(afterId, limit);
    }

    private SessionIdentityVO identify(String token) {
        if (token == null || token.isBlank()) {
            throw new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED);
        }
        IOpsSessionPort.OpsSessionRefVO session = sessions.find(token)
                .orElseThrow(() -> new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED));
        try {
            return system.session(session.userId(), session.authVersion());
        } catch (OpsException failure) {
            if (failure.getError() == OpsErrorCodeEnum.UNAUTHENTICATED) {
                revokePreservingFailure(token, failure);
            }
            throw failure;
        }
    }

    private void reserveLoginName(UserSummaryVO user) {
        // 登录名冲突时，账号、角色和审计随用例事务一并回滚。
        if (!loginIdentities.reserveUsername(AccountTypeEnum.OPERATOR, user.id(), user.username())) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "登录名已存在");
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
