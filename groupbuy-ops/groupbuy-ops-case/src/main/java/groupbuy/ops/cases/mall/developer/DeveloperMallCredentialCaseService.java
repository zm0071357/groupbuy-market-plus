package groupbuy.ops.cases.mall.developer;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallCredentialIssuanceRepository;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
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

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CREDENTIAL;

/** 由商城授权成员领取或轮换接口凭证。 */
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
        String attemptId = UUID.randomUUID().toString();
        // 在短事务内核对实时授权并预留。提交后凭证调用不占数据库行锁。
        mallRepository.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, accountId, CREDENTIAL);
            issuance.reserve(mallId, attemptId);
            return null;
        });

        CredentialVO credential;
        try {
            credential = core.rotateMallCredential(mallId);
        } catch (OpsException failure) {
            if (failure.getError() == OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN) {
                throw uncertain(mallId, accountId, attemptId);
            }
            // 核心明确拒绝请求时，可以立即让其他商城管理操作继续。
            finish(mallId, attemptId);
            if (failure.getError() == OpsErrorCodeEnum.CORE_UNAVAILABLE) {
                throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "暂时无法访问拼团核心服务");
            }
            throw failure;
        }
        // 迟到的响应可能对应已过期或已被替代的尝试，只有确认本次预留仍有效才能展示密钥。
        if (!finish(mallId, attemptId)) {
            throw uncertain(mallId, accountId, attemptId);
        }
        log.info("商城凭证签发成功 mallId={} accountId={} attemptId={}", mallId, accountId, attemptId);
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
                "凭证签发结果暂未确认。请先核对商城接入状态，确认需要时再重新签发并更新商城配置。");
    }
}
