package groupbuy.ops.cases.mall.developer;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallCredentialIssuanceRepository;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.WebhookStatusVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.WebhookSecretVO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.function.Supplier;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.WEBHOOK_KEY;
import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CREDENTIAL;

/** 按独立授权管理接口密钥和回调签名密钥。 */
@MerchantFeatureComponent
@Service
@Slf4j
public class DeveloperMallCredentialCaseService {

    private final DeveloperMallService malls;
    private final IDeveloperMallRepository mallRepository;
    private final IDeveloperMallCredentialIssuanceRepository issuance;
    private final ICoreMallManagementPort core;

    public DeveloperMallCredentialCaseService(DeveloperMallService malls, IDeveloperMallRepository mallRepository,
                                               IDeveloperMallCredentialIssuanceRepository issuance,
                                               ICoreMallManagementPort core) {
        this.malls = malls;
        this.mallRepository = mallRepository;
        this.issuance = issuance;
        this.core = core;
    }

    /** 每次主动签发都会立即替换同一商城的旧凭证。 */
    @Transactional(propagation = Propagation.NEVER)
    public CredentialVO issue(long accountId, String mallId) {
        return reserved(accountId, mallId, CREDENTIAL, () -> core.rotateMallCredential(mallId));
    }

    /** 只向具有独立回调权限的当前成员展示版本信息。 */
    public WebhookStatusVO webhookStatus(long accountId, String mallId) {
        malls.requirePermission(mallId, accountId, WEBHOOK_KEY);
        try {
            return core.webhookStatus(mallId);
        } catch (OpsException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "无法读取回调密钥状态，请稍后刷新");
        }
    }

    /** 按页面读取到的版本生成，防止覆盖其他成员刚生成的密钥。 */
    @Transactional(propagation = Propagation.NEVER)
    public WebhookSecretVO generateWebhook(long accountId, String mallId, int revision) {
        return reserved(accountId, mallId, WEBHOOK_KEY, () -> core.generateWebhook(mallId, accountId, revision));
    }

    /** 启用用户明确确认的待用版本，保留与成员授权变更互斥的预留。 */
    @Transactional(propagation = Propagation.NEVER)
    public void activateWebhook(long accountId, String mallId, int revision) {
        reserved(accountId, mallId, WEBHOOK_KEY, () -> {
            core.activateWebhook(mallId, accountId, revision);
            return null;
        });
    }

    private <T> T reserved(long accountId, String mallId, DeveloperMallPermissionEnum permission, Supplier<T> operation) {
        String attemptId = UUID.randomUUID().toString();
        // 在短事务内核对实时授权并预留。提交后凭证调用不占数据库行锁。
        mallRepository.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, accountId, permission);
            issuance.reserve(mallId, attemptId);
            return null;
        });

        T credential;
        try {
            credential = operation.get();
        } catch (OpsException failure) {
            if (failure.getError() == OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN) {
                throw uncertain(mallId, accountId, attemptId);
            }
            // 核心明确拒绝请求时，可以立即让其他商城管理操作继续。
            finish(mallId, attemptId);
            if (failure.getError() == OpsErrorCodeEnum.CORE_UNAVAILABLE) {
                throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "暂时无法访问拼团核心服务");
            }
            if (failure.getError() == OpsErrorCodeEnum.CONFLICT) {
                throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "密钥状态已变化，请刷新后核对版本");
            }
            if (permission == WEBHOOK_KEY && failure.getError() == OpsErrorCodeEnum.NOT_FOUND) {
                throw new MerchantException(MerchantErrorCodeEnum.NOT_FOUND);
            }
            if (permission == WEBHOOK_KEY && failure.getError() == OpsErrorCodeEnum.INVALID_PARAMETER) {
                throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
            }
            throw failure;
        }
        // 迟到的响应可能对应已过期或已被替代的尝试，只有确认本次预留仍有效才能展示密钥。
        if (!finish(mallId, attemptId)) {
            throw uncertain(mallId, accountId, attemptId);
        }
        log.info("商城凭证操作成功 mallId={} accountId={} permission={} attemptId={}", mallId, accountId, permission, attemptId);
        return credential;
    }

    private boolean finish(String mallId, String attemptId) {
        try {
            return issuance.finish(mallId, attemptId);
        } catch (RuntimeException failure) {
            log.warn("商城凭证签发预留结束失败 mallId={} attemptId={} errorType={}", mallId, attemptId,
                    failure.getClass().getSimpleName());
            return false;
        }
    }

    private MerchantException uncertain(String mallId, long accountId, String attemptId) {
        log.warn("商城凭证签发结果未知 mallId={} accountId={} attemptId={}", mallId, accountId, attemptId);
        return new MerchantException(MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN,
                "凭证操作结果暂未确认，请刷新并核对当前状态，切勿直接重复操作。");
    }
}
