package groupbuy.ops.cases.account.ops.impl;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.cases.account.ops.IOpsLogoutCaseService;
import groupbuy.ops.cases.account.ops.IOpsSystemCaseService;
import groupbuy.ops.domain.account.ops.configuration.model.valobj.DccPermissionEnum;
import groupbuy.ops.domain.account.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO;
import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels;
import groupbuy.ops.domain.mall.management.model.valobj.MallManagementPermissionEnum;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallOnboardingPermissionEnum;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopOnboardingPermissionEnum;
import groupbuy.ops.domain.account.ops.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.account.ops.model.valobj.UserSummaryVO;
import groupbuy.ops.domain.account.ops.adapter.port.IOpsSessionPort;
import groupbuy.ops.domain.account.ops.service.ISystemManagementService;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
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
    private IOpsLogoutCaseService opsLogout;

    @Resource
    private IPlatformLoginRepository loginIdentities;

    @Override
    public Login login(String username, String password) {
        return login(username, password, OpsPlatformEnum.EXTERNAL);
    }

    @Override
    public Login login(String username, String password, OpsPlatformEnum platform) {
        return openSession(system.login(username, password), platform);
    }

    @Override
    public Login loginWithVerifiedEmail(long userId) {
        return openSession(system.loginWithVerifiedEmail(userId), OpsPlatformEnum.EXTERNAL);
    }

    private Login openSession(SessionIdentityVO identity, OpsPlatformEnum platform) {
        platform.requireAccess(identity);
        SessionAccount account = sessionAccount(identity.forPlatform(platform));
        String token = sessions.issue(identity.id(), identity.authVersion(), platform);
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
        return current(token, OpsPlatformEnum.EXTERNAL);
    }

    @Override
    @Transactional(readOnly = true)
    public SessionIdentityVO current(String token, OpsPlatformEnum platform) {
        SessionIdentityVO identity = identify(token, platform);
        platform.requireAccess(identity);
        sessions.touch(token);
        return identity;
    }

    @Override
    public SessionIdentityVO sessionView(SessionIdentityVO actor) {
        Set<String> granted = new HashSet<>();
        actor.permissions().forEach(permission -> granted.add(permission.code()));
        Set<String> publishedPermissions = new HashSet<>();
        if (actor.platform() == OpsPlatformEnum.EXTERNAL && granted.contains(MallOnboardingPermissionEnum.LIST.code())) {
            publishedPermissions.addAll(Set.of(MallOnboardingPermissionEnum.DIRECTORY.code(),
                    MallOnboardingPermissionEnum.MENU.code(), MallOnboardingPermissionEnum.LIST.code(),
                    MallOnboardingPermissionEnum.REVIEW.code()));
        }
        if (actor.platform() == OpsPlatformEnum.EXTERNAL && granted.contains(ShopOnboardingPermissionEnum.LIST.code())) {
            publishedPermissions.addAll(Set.of(MallOnboardingPermissionEnum.DIRECTORY.code(),
                    ShopOnboardingPermissionEnum.MENU.code(), ShopOnboardingPermissionEnum.LIST.code(),
                    ShopOnboardingPermissionEnum.REVIEW.code()));
        }
        if (granted.contains(MallManagementPermissionEnum.LIST.code())) {
            publishedPermissions.add(MallOnboardingPermissionEnum.DIRECTORY.code());
            for (MallManagementPermissionEnum permission : MallManagementPermissionEnum.values()) {
                if (permission.shouldPublish(actor)) {
                    publishedPermissions.add(permission.code());
                }
            }
        }
        if (granted.contains(DccPermissionEnum.LIST.code())) {
            for (DccPermissionEnum permission : DccPermissionEnum.values()) {
                if (permission.shouldPublish(actor)) {
                    publishedPermissions.add(permission.code());
                }
            }
        }
        if (ActivityEnforcementModels.canOperate(actor)) {
            publishedPermissions.add(ActivityEnforcementModels.PERMISSION);
        }
        List<PermissionGrantVO> visiblePermissions = actor.permissions().stream()
                .filter(permission -> "system".equals(permission.code()) || permission.code().startsWith("system:")
                        || publishedPermissions.contains(permission.code()))
                .toList();
        return new SessionIdentityVO(actor.id(), actor.username(), actor.displayName(), actor.authVersion(),
                actor.roles(), visiblePermissions, actor.platform());
    }

    @Override
    public SessionAccount sessionAccount(SessionIdentityVO actor) {
        String email = loginIdentities.findByAccount(AccountTypeEnum.OPERATOR, actor.id())
                .map(PlatformLoginIdentityVO::verifiedEmail).orElse(null);
        return new SessionAccount(sessionView(actor), email);
    }

    @Override
    public void logout(String token, SessionIdentityVO actor) {
        opsLogout.logout(token, actor.id());
    }

    @Override
    public void bootstrap(String username, String password) {
        system.bootstrap(username, password);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserSummaryVO> users(SessionIdentityVO actor, long afterId, int limit) {
        return system.listUsers(actor, afterId, limit);
    }

    @Override
    public UserSummaryVO create(SessionIdentityVO actor, String username, String displayName, String password, Set<RoleCodeEnum> roles) {
        return system.createUser(actor, username, displayName, password, roles);
    }

    @Override
    public void setEnabled(SessionIdentityVO actor, long userId, boolean enabled) {
        system.setEnabled(actor, userId, enabled);
    }

    @Override
    public void resetPassword(SessionIdentityVO actor, long userId, String password) {
        system.resetPassword(actor, userId, password);
    }

    @Override
    public void assignRoles(SessionIdentityVO actor, long userId, Set<RoleCodeEnum> roles) {
        system.assignRoles(actor, userId, roles);
    }

    @Override
    public List<RoleCodeEnum> roles(SessionIdentityVO actor) {
        return system.listRoles(actor);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionGrantVO> permissions(SessionIdentityVO actor) {
        return system.listPermissions(actor);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEntryVO> auditLogs(SessionIdentityVO actor, long afterId, int limit) {
        return system.listAudits(actor, afterId, limit);
    }

    private SessionIdentityVO identify(String token, OpsPlatformEnum platform) {
        if (token == null || token.isBlank()) {
            throw new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED);
        }
        IOpsSessionPort.OpsSessionRefVO session = sessions.find(token)
                .orElseThrow(() -> new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED));
        if (session.platform() != platform) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
        try {
            return system.session(session.userId(), session.authVersion()).forPlatform(platform);
        } catch (OpsException failure) {
            if (failure.getError() == OpsErrorCodeEnum.UNAUTHENTICATED) {
                revokePreservingFailure(token, failure);
            }
            throw failure;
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
