package groupbuy.ops.cases.mall.onboarding.impl;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationActorVO;
import groupbuy.ops.cases.mall.onboarding.IMallOnboardingCaseService;
import groupbuy.ops.domain.account.merchant.adapter.repository.IMerchantAccountRepository;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.onboarding.adapter.port.ICoreMallRegistrationPort;
import groupbuy.ops.domain.mall.onboarding.adapter.repository.IMallApplicationRepository;
import groupbuy.ops.domain.mall.onboarding.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallOnboardingPermissionEnum;
import groupbuy.ops.domain.mall.onboarding.adapter.repository.ISubmissionKeyRepository;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.types.common.SanitizedException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/** 编排开发者入驻、运营审核和自动登记。 */
@Slf4j
@Service
public class MallOnboardingCaseService implements IMallOnboardingCaseService {
    private static final Pattern SUBMISSION_KEY = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final String ACTIVATE_ACTION = "ACTIVATE_MALL_APPLICATION";

    @Resource
    private IMallApplicationRepository applications;

    @Resource
    private ICoreMallRegistrationPort core;

    @Resource
    private DeveloperMallService developers;

    @Resource
    private ObjectProvider<IMerchantAccountRepository> merchantAccounts;

    @Resource
    private ObjectProvider<ISubmissionKeyRepository> merchantSubmissions;

    /** 首次提交无需商城编号，重试按可信申请人及幂等键定位。 */
    @Override
    public MallApplicationEntity submit(MallApplicationActorVO applicant, String key, MallApplicationDetailsVO details) {
        if (key == null || !SUBMISSION_KEY.matcher(key).matches()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "缺少有效的提交幂等键");
        }
        var existing = applications.findSubmission(applicant, key);
        if (existing.isEmpty()) {
            var proposed = MallApplicationEntity.submit(applicant, key, details);
            boolean inserted = applications.insert(proposed);
            existing = applications.findSubmission(applicant, key);
            if (!inserted && existing.isEmpty()) {
                throw new OpsException(OpsErrorCodeEnum.CONFLICT, "申请登记标识发生冲突，请重试");
            }
        }
        var application = existing.orElseThrow(() -> new OpsException(OpsErrorCodeEnum.INTERNAL_ERROR));
        application.requireSameSubmission(details);
        return application;
    }

    /** 按编号分页返回当前申请人的申请。 */
    @Override
    public List<MallApplicationEntity> applicantList(MallApplicationActorVO applicant, long afterId, int limit) {
        return list(applicant, null, afterId, limit);
    }

    /** 仅查询当前申请人名下的指定申请。 */
    @Override
    public MallApplicationEntity applicantDetail(MallApplicationActorVO applicant, long id) {
        return load(id, applicant);
    }

    /** 补交已驳回的申请，沿用原申请编号。 */
    @Override
    public MallApplicationEntity resubmit(MallApplicationActorVO applicant, long id, long version, MallApplicationDetailsVO details) {
        return withLockedApplication(id, applicant, application -> {
            application.resubmit(version, details);
            applications.update(application, version);
            return application;
        });
    }

    /** 运营按状态和申请编号分页查看。 */
    @Override
    public List<MallApplicationEntity> opsList(SessionIdentityVO actor, String status, long afterId, int limit) {
        MallOnboardingPermissionEnum.LIST.require(actor);
        return list(null, MallApplicationStatusEnum.filter(status), afterId, limit);
    }

    /** 查询运营人员有权查看的指定申请。 */
    @Override
    public MallApplicationEntity opsDetail(SessionIdentityVO actor, long id) {
        MallOnboardingPermissionEnum.LIST.require(actor);
        return load(id, null);
    }

    /** 先保存审核结果，再按稳定登记标识调用核心。核心返回的商城编号与首任负责人成员关系一并保存。 */
    @Override
    public MallApplicationEntity approve(SessionIdentityVO actor, long id, long version) {
        MallOnboardingPermissionEnum.REVIEW.require(actor);
        MallApplicationEntity pending = withLockedApplication(id, null, application -> {
            if (application.getStatus() == MallApplicationStatusEnum.OPENED) {
                return application;
            }
            if (application.getStatus() == MallApplicationStatusEnum.PENDING_REVIEW) {
                application.approve(version);
                applications.saveReview(application, version, actor.id(), "APPROVE_MALL_APPLICATION");
            } else {
                application.requireActivation(version);
            }
            applications.appendAudit(id, actor.id(), ACTIVATE_ACTION, "STARTED");
            return application;
        });
        if (pending.getStatus() == MallApplicationStatusEnum.OPENED) {
            return pending;
        }
        return activate(actor, pending);
    }

    /** 驳回申请并保存此次审核原因。 */
    @Override
    public MallApplicationEntity reject(SessionIdentityVO actor, long id, long version, String reason) {
        MallOnboardingPermissionEnum.REVIEW.require(actor);
        return withLockedApplication(id, null, application -> {
            application.reject(version, reason);
            applications.saveReview(application, version, actor.id(), "REJECT_MALL_APPLICATION");
            return application;
        });
    }

    private MallApplicationEntity activate(SessionIdentityVO actor, MallApplicationEntity pending) {
        long id = pending.getId();
        try {
            var registered = core.register(pending.getRegistrationId(), pending.getMallId(),
                    pending.getDetails().name(), pending.getDetails().callbackUrl());
            if (registered == null) {
                throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
            }
            return withLockedApplication(id, null, current -> {
                if (current.getStatus() == MallApplicationStatusEnum.OPENED) {
                    return current;
                }
                current.confirmActivation(pending.getVersion(), registered.mallId());
                establishInitialOwner(current);
                applications.update(current, pending.getVersion());
                applications.appendAudit(id, actor.id(), ACTIVATE_ACTION, "SUCCESS");
                return current;
            });
        } catch (RuntimeException failure) {
            OpsException result = failure instanceof OpsException business
                    && (business.getError() == OpsErrorCodeEnum.MALL_IDENTIFIER_TAKEN
                        || business.getError() == OpsErrorCodeEnum.CORE_UNAVAILABLE)
                    ? business : new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN, "商城登记结果待确认，请刷新后重试");
            recordActivationFailure(actor.id(), id, result, failure);
            throw result;
        }
    }

    private void establishInitialOwner(MallApplicationEntity application) {
        String source = application.getApplicantSource();
        if ("DEVELOPER".equals(source)) {
            // 新申请已由开发者中心会话绑定账号，登记确认时与申请状态原子写入。
            developers.establishInitialOwner(application.getMallId(), application.getDetails().name(),
                    Long.parseLong(application.getApplicantId()));
            return;
        }
        if ("MERCHANT".equals(source)) {
            // 历史内网申请的标识不一定是开发者账号，仅补建可验证的成员关系。
            String applicant = application.getApplicantId();
            if (applicant.matches("[1-9][0-9]{0,18}")) {
                IMerchantAccountRepository accounts = merchantAccounts.getIfAvailable();
                ISubmissionKeyRepository keys = merchantSubmissions.getIfAvailable();
                if (accounts != null && keys != null) {
                    long applicantId;
                    try {
                        applicantId = Long.parseLong(applicant);
                    } catch (NumberFormatException invalid) {
                        return;
                    }
                    if (keys.hasKey(applicantId, application.getSubmissionKey())) {
                        accounts.findById(applicantId)
                                .filter(account -> account.identity().role() == AccountRoleEnum.MALL_DEVELOPER)
                                .ifPresent(account -> developers.establishInitialOwner(application.getMallId(),
                                        application.getDetails().name(), applicantId));
                    }
                }
            }
        }
    }

    private void recordActivationFailure(long actorId, long id, OpsException result, RuntimeException failure) {
        String outcome = result.getError() == OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN ? "UNKNOWN" : "FAILED";
        if (result != failure) {
            log.warn("商城登记结果待确认，申请编号={}", id, SanitizedException.forLogging(failure));
        }
        try {
            applications.appendAudit(id, actorId, ACTIVATE_ACTION, outcome);
        } catch (RuntimeException auditFailure) {
            log.error("商城登记审计写入失败，申请编号={}", id, SanitizedException.forLogging(auditFailure));
        }
    }

    private <T> T withLockedApplication(long id, MallApplicationActorVO applicant, Function<MallApplicationEntity, T> operation) {
        requireApplicationId(id);
        return applications.withLockedApplication(id, applicant, operation);
    }

    private MallApplicationEntity load(long id, MallApplicationActorVO applicant) {
        requireApplicationId(id);
        return applications.find(id, applicant, false).orElseThrow(() -> new OpsException(OpsErrorCodeEnum.NOT_FOUND));
    }

    private void requireApplicationId(long id) {
        if (id <= 0) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    private List<MallApplicationEntity> list(MallApplicationActorVO applicant, MallApplicationStatusEnum state, long afterId, int limit) {
        if (afterId < 0 || limit < 1 || limit > 100) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        return applications.list(applicant, state, afterId, limit);
    }
}
