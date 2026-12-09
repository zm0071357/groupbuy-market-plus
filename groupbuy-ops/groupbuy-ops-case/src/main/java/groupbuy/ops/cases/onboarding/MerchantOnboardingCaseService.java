package groupbuy.ops.cases.onboarding;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.cases.IMerchantOnboardingCaseService;

import groupbuy.ops.domain.account.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.onboarding.adapter.repository.ISubmissionKeyRepository;
import groupbuy.ops.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.cases.mall.MallOnboardingCaseService;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** 为已认证的商城申请人办理入驻，并保持商家接口的参数和错误语义。 */
@Slf4j
@MerchantFeatureComponent
@Service
public class MerchantOnboardingCaseService implements IMerchantOnboardingCaseService {

    @Resource
    private ISubmissionKeyRepository keys;
    @Resource
    private MallOnboardingCaseService onboarding;

    @Override
    public long requireApplicant(MerchantIdentityVO identity) {
        if (!identity.role().canApplyForMallOnboarding()) {
            throw new MerchantException(MerchantErrorCodeEnum.FORBIDDEN);
        }
        return identity.accountId();
    }

    /** 校验领域资料后持久化幂等键，使用同一键提交或重放申请。 */
    @Override
    public MallApplicationEntity submit(long applicantId, UUID submissionId, ApplicationDetailsVO details) {
        MallApplicationDetailsVO validDetails = mallDetails(details);
        String key = keys.getOrCreate(applicantId, submissionId);
        return invoke(() -> onboarding.submit(Long.toString(applicantId), key, validDetails),
                MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN);
    }

    /** 按申请编号升序查询从指定游标之后的本人申请。 */
    @Override
    public List<MallApplicationEntity> list(long applicantId, long afterId, int limit) {
        return invoke(() -> onboarding.applicantList(Long.toString(applicantId), afterId, limit),
                MerchantErrorCodeEnum.OPS_UNAVAILABLE);
    }

    /** 查看本人申请的进度。 */
    @Override
    public MallApplicationEntity detail(long applicantId, long id) {
        return invoke(() -> onboarding.applicantDetail(Long.toString(applicantId), id),
                MerchantErrorCodeEnum.OPS_UNAVAILABLE);
    }

    /** 通过原编号补交整份资料。 */
    @Override
    public MallApplicationEntity resubmit(long applicantId, long id, long version, ApplicationDetailsVO details) {
        MallApplicationDetailsVO validDetails = mallDetails(details);
        return invoke(() -> onboarding.resubmit(Long.toString(applicantId), id, version, validDetails), MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN);
    }

    /** 校验 HTTPS 地址后更新本人申请的回调地址。 */
    @Override
    public MallApplicationEntity updateCallback(long applicantId, long id, long version, String callbackUrl) {
        String address = validateCallback(callbackUrl);
        return invoke(() -> onboarding.updateCallback(Long.toString(applicantId), id, version, address),
                MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN);
    }

    private MallApplicationDetailsVO mallDetails(ApplicationDetailsVO details) {
        String address = validateCallback(details.callbackUrl());
        return invoke(() -> new MallApplicationDetailsVO(details.name(), address, details.contactName(),
                details.contactInfo()), MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN);
    }

    private String validateCallback(String address) {
        try {
            return MallApplicationDetailsVO.validateCallback(address);
        } catch (OpsException failure) {
            throw invalid("回调地址必须是有效的 HTTPS 地址，且不含账号信息、查询参数或片段");
        }
    }

    private <T> T invoke(Supplier<T> useCase, MerchantErrorCodeEnum fallback) {
        try {
            return useCase.get();
        } catch (OpsException failure) {
            // 历史商家接口按运营响应状态映射失败，并使用商家错误码的公开提示。
            MerchantErrorCodeEnum error = switch (failure.getError()) {
                case INVALID_PARAMETER -> MerchantErrorCodeEnum.INVALID_PARAMETER;
                case NOT_FOUND -> MerchantErrorCodeEnum.NOT_FOUND;
                case CONFLICT, MALL_IDENTIFIER_TAKEN -> MerchantErrorCodeEnum.CONFLICT;
                case UNAUTHENTICATED, FORBIDDEN -> MerchantErrorCodeEnum.OPS_UNAVAILABLE;
                default -> fallback;
            };
            if (error == fallback) {
                log.warn("商城入驻用例处理失败，错误类型={}", failure.getError());
            }
            throw new MerchantException(error);
        } catch (RuntimeException failure) {
            log.error("商城入驻用例执行异常，异常类型={}", failure.getClass().getName());
            throw new MerchantException(fallback);
        }
    }

    private MerchantException invalid(String message) {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, message);
    }
}
