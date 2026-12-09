package groupbuy.ops.cases.mall;

import groupbuy.ops.cases.IMallOnboardingCaseService;
import groupbuy.ops.domain.mall.adapter.port.ICoreMallRegistrationPort;
import groupbuy.ops.domain.mall.adapter.port.ICoreMallRegistrationPort.MallRegistrationCredentialVO;
import groupbuy.ops.domain.mall.adapter.repository.IMallApplicationRepository;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum;
import groupbuy.ops.domain.system.adapter.repository.ISystemRepository;
import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/** 编排申请人的入驻操作及运营审核、联调和开通。 */
@Service
public class MallOnboardingCaseService implements IMallOnboardingCaseService {
    public static final String DIRECTORY = "onboarding";
    public static final String MENU = "onboarding:application";
    public static final String LIST = MENU + ":list";
    public static final String REVIEW = MENU + ":review";
    public static final String OPEN = MENU + ":commission";

    private static final Logger LOGGER = LoggerFactory.getLogger(MallOnboardingCaseService.class);
    private static final Pattern SUBMISSION_KEY = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final String OPEN_ACTION = "OPEN_MALL_APPLICATION";

    @Resource private IMallApplicationRepository applications;
    @Resource private ISystemRepository system;
    @Resource private ICoreMallRegistrationPort core;
    @Resource private TransactionTemplate transactions;

    /** 首次提交无需商城编号，重试按可信申请人及幂等键定位。 */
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
    public List<MallApplicationEntity> applicantList(String applicant, long afterId, int limit) {
        return list(applicant, null, afterId, limit);
    }

    /** 仅查询当前申请人名下的指定申请。 */
    public MallApplicationEntity applicantDetail(String applicant, long id) {
        return load(id, applicant, false);
    }

    /** 补交已驳回的申请，沿用原申请编号。 */
    @Transactional
    public MallApplicationEntity resubmit(String applicant, long id, long version, MallApplicationDetailsVO details) {
        MallApplicationEntity application = load(id, applicant, true);
        application.resubmit(version, details);
        applications.update(application, version);
        return application;
    }

    /** 为本人待开通申请更新回调地址。 */
    @Transactional
    public MallApplicationEntity updateCallback(String applicant, long id, long version, String callbackUrl) {
        MallApplicationEntity application = load(id, applicant, true);
        if (application.updateCallback(version, callbackUrl)) {
            applications.update(application, version);
        }
        return application;
    }

    /** 运营按状态和申请编号分页查看。 */
    public List<MallApplicationEntity> opsList(SessionIdentityVO actor, String status, long afterId, int limit) {
        actor.requirePermission(LIST);
        return list(null, MallApplicationStatusEnum.filter(status), afterId, limit);
    }

    /** 查询运营人员有权查看的指定申请。 */
    public MallApplicationEntity opsDetail(SessionIdentityVO actor, long id) {
        actor.requirePermission(LIST);
        return load(id, null, false);
    }

    /** 审核通过及分配编号与审核历史一起提交。 */
    @Transactional
    public MallApplicationEntity approve(SessionIdentityVO actor, long id, long version) {
        actor.requirePermission(REVIEW);
        MallApplicationEntity application = load(id, null, true);
        application.approve(version);
        recordReview(actor, application, version, "APPROVE_MALL_APPLICATION");
        return application;
    }

    /** 驳回申请并保存此次审核原因。 */
    @Transactional
    public MallApplicationEntity reject(SessionIdentityVO actor, long id, long version, String reason) {
        actor.requirePermission(REVIEW);
        MallApplicationEntity application = load(id, null, true);
        application.reject(version, reason);
        recordReview(actor, application, version, "REJECT_MALL_APPLICATION");
        return application;
    }

    /** 保存当前地址的联调结果及运营审计。 */
    @Transactional
    public MallApplicationEntity commission(SessionIdentityVO actor, long id, long version, boolean passed, String note) {
        actor.requirePermission(REVIEW);
        MallApplicationEntity application = load(id, null, true);
        application.commission(version, passed, note);
        applications.update(application, version);
        system.appendAudit(actor.id(), "COMMISSION_MALL_APPLICATION", Long.toString(id), "SUCCESS");
        return application;
    }

    /** 超管先冻结开通资料，核心确认后使用另一个本地事务写回。 */
    public MallRegistrationCredentialVO open(SessionIdentityVO actor, long id, long version) {
        actor.requirePermission(OPEN);
        if (!actor.roles().contains(RoleCodeEnum.SUPER_ADMIN)) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
        String target = Long.toString(id);
        MallApplicationEntity frozen = Objects.requireNonNull(transactions.execute(transaction -> {
            MallApplicationEntity application = load(id, null, true);
            if (application.getStatus() != MallApplicationStatusEnum.OPENED) {
                if (application.freezeOpening(version)) {
                    applications.update(application, version);
                }
                system.appendAudit(actor.id(), OPEN_ACTION, target, "STARTED");
            }
            return application;
        }));
        if (frozen.getStatus() == MallApplicationStatusEnum.OPENED) {
            return new MallRegistrationCredentialVO(frozen.getMallId(), null);
        }
        try {
            MallRegistrationCredentialVO issued = core.register(frozen.getRegistrationId(), frozen.getMallId(),
                    frozen.getDetails().name(), frozen.getDetails().callbackUrl());
            if (issued == null || !frozen.getMallId().equals(issued.mallId())) {
                throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
            }
            transactions.executeWithoutResult(transaction -> {
                MallApplicationEntity current = load(id, null, true);
                if (current.getStatus() != MallApplicationStatusEnum.OPENED) {
                    current.confirmOpening(frozen.getVersion());
                    applications.update(current, frozen.getVersion());
                }
                system.appendAudit(actor.id(), OPEN_ACTION, target, "SUCCESS");
            });
            return issued;
        } catch (RuntimeException failure) {
            OpsException result = failure instanceof OpsException business
                    && (business.getError() == OpsErrorCodeEnum.MALL_IDENTIFIER_TAKEN
                        || business.getError() == OpsErrorCodeEnum.CORE_UNAVAILABLE)
                    ? business : new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN, "开通结果待确认，请刷新后按原申请重试");
            recordOpenFailure(actor.id(), target, result, failure);
            throw result;
        }
    }

    private void recordReview(SessionIdentityVO actor, MallApplicationEntity application, long version, String action) {
        applications.update(application, version);
        applications.appendReview(application, actor.id());
        system.appendAudit(actor.id(), action, Long.toString(application.getId()), "SUCCESS");
    }

    private void recordOpenFailure(long actorId, String target, OpsException result, RuntimeException failure) {
        String outcome = result.getError() == OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN ? "UNKNOWN" : "FAILED";
        if (result != failure) {
            LOGGER.warn("商城开通结果待确认，申请编号={}，异常类型={}", target, failure.getClass().getName());
        }
        try {
            system.appendAudit(actorId, OPEN_ACTION, target, outcome);
        } catch (RuntimeException auditFailure) {
            LOGGER.error("商城开通审计写入失败，申请编号={}，异常类型={}", target, auditFailure.getClass().getName());
        }
    }

    private MallApplicationEntity load(long id, String applicant, boolean lock) {
        if (id <= 0) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        return applications.find(id, applicant, lock).orElseThrow(() -> new OpsException(OpsErrorCodeEnum.NOT_FOUND));
    }

    private List<MallApplicationEntity> list(String applicant, MallApplicationStatusEnum state, long afterId, int limit) {
        if (afterId < 0 || limit < 1 || limit > 100) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        return applications.list(applicant, state, afterId, limit);
    }
}
