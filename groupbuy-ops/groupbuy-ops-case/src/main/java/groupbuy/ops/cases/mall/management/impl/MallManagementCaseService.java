package groupbuy.ops.cases.mall.management.impl;

import groupbuy.ops.domain.mall.management.model.valobj.MallNotificationConfigVO;
import groupbuy.ops.cases.mall.management.IMallManagementCaseService;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.MallVO;
import groupbuy.ops.domain.mall.management.model.valobj.MallManagementPermissionEnum;
import groupbuy.ops.domain.account.ops.adapter.repository.ISystemRepository;
import groupbuy.ops.domain.account.ops.model.entity.OpsUserEntity;
import groupbuy.ops.domain.account.ops.model.valobj.InternalDeveloperVO;
import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/** 校验运营权限并调用核心正式商城管理能力。 */
@Service
public class MallManagementCaseService implements IMallManagementCaseService {
    @Resource
    private ICoreMallManagementPort core;
    @Resource
    private ISystemRepository accounts;

    @Override
    public List<MallVO> list(SessionIdentityVO actor, String afterMallId, int limit) {
        MallManagementPermissionEnum.LIST.require(actor);
        return core.listMalls(actor.platform(), ownerScope(actor), afterMallId, limit);
    }

    @Override
    public MallVO detail(SessionIdentityVO actor, String mallId) {
        MallManagementPermissionEnum.LIST.require(actor);
        return core.findMall(actor.platform(), ownerScope(actor), mallId);
    }

    @Override
    public List<InternalDeveloperVO> internalDevelopers(SessionIdentityVO actor, String query, int limit) {
        requireInternalRegistrar(actor);
        if (query == null || query.length() > 64 || limit < 1 || limit > 50) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        return accounts.findInternalDevelopers(query.strip(), limit);
    }

    @Override
    public CredentialVO register(SessionIdentityVO actor, String mallId, String name, Long ownerAccountId,
                                 MallNotificationConfigVO notify) {
        MallManagementPermissionEnum.REGISTER.require(actor);
        if (actor.platform() == OpsPlatformEnum.EXTERNAL) {
            if (ownerAccountId != null) {
                throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
            }
            return core.registerMall(actor.platform(), mallId, name.strip(), null, notify.forPlatform(actor.platform()));
        }
        if (!notify.isEmpty()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请在登记后设置交易通知");
        }
        if (ownerAccountId == null || ownerAccountId <= 0) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请选择首任负责人");
        }
        return accounts.withAdministrationLock(() -> {
            // 登记完成前串行检查账号状态，避免负责人资格在核心写入前被收回。
            accounts.findUser(ownerAccountId).filter(OpsUserEntity::enabled)
                    .filter(user -> user.roles().equals(Set.of(RoleCodeEnum.INTERNAL_DEVELOPER)))
                    .orElseThrow(() -> new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "负责人必须是已启用的内部开发者"));
            return core.registerMall(actor.platform(), mallId, name.strip(), ownerAccountId, null);
        });
    }

    @Override
    public void update(SessionIdentityVO actor, String mallId, String name, MallNotificationConfigVO notify) {
        MallManagementPermissionEnum.RENAME.require(actor);
        MallNotificationConfigVO config = notify.isEmpty() ? null : notify.forPlatform(actor.platform());
        core.updateMall(actor.platform(), ownerScope(actor), mallId, name.strip(), config);
    }

    @Override
    public void updateNotification(SessionIdentityVO actor, String mallId, MallNotificationConfigVO notify) {
        MallManagementPermissionEnum.RENAME.require(actor);
        if (actor.platform() != OpsPlatformEnum.INTERNAL) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
        core.updateMallNotification(actor.platform(), ownerScope(actor), mallId, notify.forPlatform(actor.platform()));
    }

    @Override
    public void setEnabled(SessionIdentityVO actor, String mallId, boolean enabled) {
        MallManagementPermissionEnum.ENABLE.require(actor);
        core.setMallEnabled(actor.platform(), mallId, enabled);
    }

    @Override
    public CredentialVO rotateCredential(SessionIdentityVO actor, String mallId) {
        MallManagementPermissionEnum.ROTATE.require(actor);
        return core.rotateMallCredential(actor.platform(), mallId);
    }

    private void requireInternalRegistrar(SessionIdentityVO actor) {
        MallManagementPermissionEnum.REGISTER.require(actor);
        if (actor.platform() != OpsPlatformEnum.INTERNAL) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
    }

    private Long ownerScope(SessionIdentityVO actor) {
        return actor.roles().contains(RoleCodeEnum.INTERNAL_DEVELOPER) ? actor.id() : null;
    }
}
