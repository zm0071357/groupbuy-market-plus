package groupbuy.ops.cases.mall.developer.impl;

import groupbuy.ops.cases.mall.developer.IOpsDeveloperMallRecoveryCaseService;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService.Page;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallOnboardingPermissionEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/** 将平台审核权限、审核身份和运营响应语义与商城交接规则衔接。 */
@Service
public class OpsDeveloperMallRecoveryCaseService implements IOpsDeveloperMallRecoveryCaseService {

    private final DeveloperMallService malls;

    public OpsDeveloperMallRecoveryCaseService(DeveloperMallService malls) {
        this.malls = malls;
    }

    @Override
    public Page<DeveloperMallTransferEntity> recoveryRequests(SessionIdentityVO actor, String status, long after,
                                                               int limit) {
        MallOnboardingPermissionEnum.REVIEW.require(actor);
        return forOperator(() -> malls.recoveryRequests(recoveryFilter(status), after, limit));
    }

    private static TransferStatus recoveryFilter(String status) {
        if ("ALL".equals(status)) {
            return null;
        }
        try {
            return TransferStatus.valueOf(status);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    @Override
    public void reviewRecovery(SessionIdentityVO actor, long id, boolean approved, String reason) {
        MallOnboardingPermissionEnum.REVIEW.require(actor);
        forOperator(() -> {
            malls.reviewRecovery(actor.id(), id, approved, reason);
            return null;
        });
    }

    private static <T> T forOperator(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (MerchantException failure) {
            OpsErrorCodeEnum error = switch (failure.getError()) {
                case NOT_FOUND -> OpsErrorCodeEnum.NOT_FOUND;
                case CONFLICT -> OpsErrorCodeEnum.CONFLICT;
                case INVALID_PARAMETER -> OpsErrorCodeEnum.INVALID_PARAMETER;
                case FORBIDDEN -> OpsErrorCodeEnum.FORBIDDEN;
                default -> OpsErrorCodeEnum.INTERNAL_ERROR;
            };
            throw new OpsException(error, failure.getMessage());
        }
    }
}
