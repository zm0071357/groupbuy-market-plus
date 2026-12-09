package groupbuy.ops.cases.mall;

import groupbuy.ops.cases.IMallOnboardingCaseService;
import groupbuy.ops.domain.mall.adapter.port.ICoreMallRegistrationPort;
import groupbuy.ops.domain.mall.adapter.port.ICoreMallRegistrationPort.MallRegistrationCredentialVO;
import groupbuy.ops.domain.mall.adapter.repository.IMallApplicationRepository;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum;
import groupbuy.ops.domain.mall.model.valobj.MallOnboardingPermissionEnum;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import groupbuy.ops.types.common.SanitizedException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/** 编排申请人的入驻操作及运营审核、联调和开通。 */
@Slf4j
@Service
public class MallOnboardingCaseService implements IMallOnboardingCaseService {
    private static final Pattern SUBMISSION_KEY = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final String OPEN_ACTION = "OPEN_MALL_APPLICATION";

    @Resource
    private IMallApplicationRepository applications;

    @Resource
    private ICoreMallRegistrationPort core;

    /** 首次提交无需商城编号，重试按可信申请人及幂等键定位。 */
    @Override
    public MallApplicationEntity submit(String applicant, String key, MallApplicationDetailsVO details) {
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
    public List<MallApplicationEntity> applicantList(String applicant, long afterId, int limit) {
        return list(applicant, null, afterId, limit);
    }

    /** 仅查询当前申请人名下的指定申请。 */
    @Override
    public MallApplicationEntity applicantDetail(String applicant, long id) {
        return load(id, applicant);
    }

    /** 补交已驳回的申请，沿用原申请编号。 */
    @Override
    public MallApplicationEntity resubmit(String applicant, long id, long version, MallApplicationDetailsVO details) {
        return withLockedApplication(id, applicant, application -> {
            application.resubmit(version, details);
            applications.update(application, version);
            return application;
        });
    }

    /** 为本人待开通申请更新回调地址。 */
    @Override
    public MallApplicationEntity updateCallback(String applicant, long id, long version, String callbackUrl) {
        return withLockedApplication(id, applicant, application -> {
            if (application.updateCallback(version, callbackUrl)) {
                applications.update(application, version);
            }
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

    /** 审核通过及分配编号与审核历史一起提交。 */
    @Override
    public MallApplicationEntity approve(SessionIdentityVO actor, long id, long version) {
        MallOnboardingPermissionEnum.REVIEW.require(actor);
        return withLockedApplication(id, null, application -> {
            application.approve(version);
            applications.saveReview(application, version, actor.id(), "APPROVE_MALL_APPLICATION");
            return application;
        });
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

    /** 保存当前地址的联调结果及运营审计。 */
    @Override
    public MallApplicationEntity commission(SessionIdentityVO actor, long id, long version, boolean passed, String note) {
        MallOnboardingPermissionEnum.REVIEW.require(actor);
        return withLockedApplication(id, null, application -> {
            application.commission(version, passed, note);
            applications.update(application, version);
            applications.appendAudit(id, actor.id(), "COMMISSION_MALL_APPLICATION", "SUCCESS");
            return application;
        });
    }

    /** 超管先冻结开通资料，核心确认后使用另一个本地事务写回。 */
    @Override
    public MallRegistrationCredentialVO open(SessionIdentityVO actor, long id, long version) {
        MallOnboardingPermissionEnum.OPEN.require(actor);
        MallApplicationEntity frozen = withLockedApplication(id, null, application -> {
            if (application.getStatus() != MallApplicationStatusEnum.OPENED) {
                if (application.freezeOpening(version)) {
                    applications.update(application, version);
                }
                applications.appendAudit(id, actor.id(), OPEN_ACTION, "STARTED");
            }
            return application;
        });
        if (frozen.getStatus() == MallApplicationStatusEnum.OPENED) {
            return new MallRegistrationCredentialVO(frozen.getMallId(), null);
        }
        try {
            MallRegistrationCredentialVO issued = core.register(frozen.getRegistrationId(), frozen.getMallId(),
                    frozen.getDetails().name(), frozen.getDetails().callbackUrl());
            if (issued == null || !frozen.getMallId().equals(issued.mallId())) {
                throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
            }
            withLockedApplication(id, null, current -> {
                if (current.getStatus() != MallApplicationStatusEnum.OPENED) {
                    current.confirmOpening(frozen.getVersion());
                    applications.update(current, frozen.getVersion());
                }
                applications.appendAudit(id, actor.id(), OPEN_ACTION, "SUCCESS");
                return null;
            });
            return issued;
        } catch (RuntimeException failure) {
            OpsException result = failure instanceof OpsException business
                    && (business.getError() == OpsErrorCodeEnum.MALL_IDENTIFIER_TAKEN
                        || business.getError() == OpsErrorCodeEnum.CORE_UNAVAILABLE)
                    ? business : new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN, "开通结果待确认，请刷新后按原申请重试");
            recordOpenFailure(actor.id(), id, result, failure);
            throw result;
        }
    }

    private void recordOpenFailure(long actorId, long id, OpsException result, RuntimeException failure) {
        String outcome = result.getError() == OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN ? "UNKNOWN" : "FAILED";
        if (result != failure) {
            log.warn("商城开通结果待确认，申请编号={}", id, SanitizedException.forLogging(failure));
        }
        try {
            applications.appendAudit(id, actorId, OPEN_ACTION, outcome);
        } catch (RuntimeException auditFailure) {
            log.error("商城开通审计写入失败，申请编号={}", id, SanitizedException.forLogging(auditFailure));
        }
    }

    private <T> T withLockedApplication(long id, String applicant, Function<MallApplicationEntity, T> operation) {
        requireApplicationId(id);
        return applications.withLockedApplication(id, applicant, operation);
    }

    private MallApplicationEntity load(long id, String applicant) {
        requireApplicationId(id);
        return applications.find(id, applicant, false).orElseThrow(() -> new OpsException(OpsErrorCodeEnum.NOT_FOUND));
    }

    private void requireApplicationId(long id) {
        if (id <= 0) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    private List<MallApplicationEntity> list(String applicant, MallApplicationStatusEnum state, long afterId, int limit) {
        if (afterId < 0 || limit < 1 || limit > 100) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        return applications.list(applicant, state, afterId, limit);
    }
}
