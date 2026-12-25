package groupbuy.ops.cases.mall.onboarding.impl;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationActorVO;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.cases.mall.onboarding.IMerchantOnboardingCaseService;

import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.mall.onboarding.adapter.repository.ISubmissionKeyRepository;
import groupbuy.ops.domain.mall.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.cases.mall.onboarding.IMallOnboardingCaseService;
import groupbuy.ops.domain.mall.onboarding.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.types.exception.OpsException;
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
    private IMallOnboardingCaseService onboarding;

    @Override
    public long requireApplicant(MerchantIdentityVO identity) {
        return identity.requireMallApplicantId();
    }

    /** 校验领域资料后持久化幂等键，使用同一键提交或重放申请。 */
    @Override
    public MallApplicationEntity submit(long applicantId, UUID submissionId, ApplicationDetailsVO details) {
        MallApplicationDetailsVO validDetails = mallDetails(details);
        String key = keys.getOrCreate(applicantId, submissionId);
        return invoke(() -> onboarding.submit(MallApplicationActorVO.developer(applicantId), key, validDetails),
                MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN);
    }

    /** 按申请编号升序查询从指定游标之后的本人申请。 */
    @Override
    public List<MallApplicationEntity> list(long applicantId, long afterId, int limit) {
        return invoke(() -> onboarding.applicantList(MallApplicationActorVO.developer(applicantId), afterId, limit),
                MerchantErrorCodeEnum.OPS_UNAVAILABLE);
    }

    /** 查看本人申请的进度。 */
    @Override
    public MallApplicationEntity detail(long applicantId, long id) {
        return invoke(() -> onboarding.applicantDetail(MallApplicationActorVO.developer(applicantId), id),
                MerchantErrorCodeEnum.OPS_UNAVAILABLE);
    }

    /** 通过原编号补交整份资料。 */
    @Override
    public MallApplicationEntity resubmit(long applicantId, long id, long version, ApplicationDetailsVO details) {
        MallApplicationDetailsVO validDetails = mallDetails(details);
        return invoke(() -> onboarding.resubmit(MallApplicationActorVO.developer(applicantId), id, version, validDetails), MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN);
    }

    private MallApplicationDetailsVO mallDetails(ApplicationDetailsVO details) {
        try {
            return MallApplicationDetailsVO.developerApplication(details.name(), details.legalEntity(),
                    details.website(), details.contactName(), details.contactInfo());
        } catch (OpsException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, failure.getMessage());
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

}
