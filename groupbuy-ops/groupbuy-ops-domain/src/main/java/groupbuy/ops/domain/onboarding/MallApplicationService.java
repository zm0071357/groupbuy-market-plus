package groupbuy.ops.domain.onboarding;

import groupbuy.ops.domain.configuration.CoreConfigurationPort;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Credential;
import groupbuy.ops.domain.onboarding.MallApplication.Status;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

import static groupbuy.ops.domain.configuration.service.ParameterConfigurationService.MALL_REGISTER;

/** 编排商城入驻申请、内部审核及联调后的正式开通。 */
@Service
public class MallApplicationService {

    public static final String LIST = "onboarding:application:list";
    public static final String REVIEW = "onboarding:application:review";
    public static final String COMMISSION = "onboarding:application:commission";

    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");

    private final MallApplicationRepository repository;
    private final CoreConfigurationPort core;
    private final SystemRepository system;

    public MallApplicationService(MallApplicationRepository repository, CoreConfigurationPort core,
                                  SystemRepository system) {
        this.repository = repository;
        this.core = core;
        this.system = system;
    }

    /** 申请人可提交一次申请，同归属的重复提交返回已有记录。 */
    public MallApplication submit(String applicantId, Details details) {
        validate(applicantId, details);
        var existing = repository.find(details.mallId(), applicantId);
        if (existing.isPresent()) {
            return existing.get();
        }
        Instant now = Instant.now();
        repository.insert(fromDetails(0L, UUID.randomUUID().toString(), applicantId, details, now, now));
        return repository.find(details.mallId(), applicantId)
                .orElseThrow(() -> new OpsException(OpsError.INTERNAL_ERROR));
    }

    /** 只向申请人返回本人的申请。 */
    public MallApplication applicantDetail(String applicantId, long id) {
        return requireOwner(load(id, false), applicantId);
    }

    /** 驳回后可补充资料，保留申请标识与商城标识。 */
    public MallApplication resubmit(String applicantId, long id, Details details) {
        validate(applicantId, details);
        return system.writeInTransaction(() -> {
            MallApplication previous = requireOwner(load(id, true), applicantId);
            if (!previous.mallId().equals(details.mallId())) {
                throw new OpsException(OpsError.INVALID_PARAMETER, "补交时不可修改商城标识");
            }
            requireState(previous, Status.REJECTED);
            return save(previous, fromDetails(id, previous.registrationId(), applicantId, details,
                    previous.createdAt(), Instant.now()));
        });
    }

    /** 运营人员按待办状态分页查询申请。 */
    public List<MallApplication> list(long actorId, Status status, long afterId, int limit) {
        requirePermission(actorId, LIST);
        if (afterId < 0 || limit < 1 || limit > 100) {
            throw new OpsException(OpsError.INVALID_PARAMETER);
        }
        return repository.list(status, afterId, limit);
    }

    /** 运营人员查看申请详情。 */
    public MallApplication detail(long actorId, long id) {
        requirePermission(actorId, LIST);
        return load(id, false);
    }

    /** 统计指定待办状态，调用方负责校验运营权限。 */
    public long count(Status status) {
        return repository.count(status);
    }

    /** 审核通过后进入待开通，商城需完成联调。 */
    public MallApplication approve(long actorId, long id) {
        return change(actorId, id, Status.PENDING_REVIEW, "APPROVE_MALL_APPLICATION",
                row -> row.transition(Status.PENDING_OPEN, null, false, null, Instant.now()));
    }

    /** 驳回待审申请，并向申请人提供原因。 */
    public MallApplication reject(long actorId, long id, String reason) {
        if (!validText(reason, 500)) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "请填写不超过 500 字的驳回原因");
        }
        return change(actorId, id, Status.PENDING_REVIEW, "REJECT_MALL_APPLICATION",
                row -> row.transition(Status.REJECTED, reason.strip(), false, null, Instant.now()));
    }

    /** 登记测试环境的联调结果，更新正式开通的前置条件。 */
    public MallApplication commission(long actorId, long id, boolean passed, String note) {
        if (!validText(note, 500)) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "请填写不超过 500 字的联调记录");
        }
        return change(actorId, id, Status.PENDING_OPEN, "COMMISSION_MALL_APPLICATION",
                row -> row.transition(Status.PENDING_OPEN, null, passed, note.strip(), Instant.now()));
    }

    /** 通过核心开通并确认申请状态，重试时不重新签发凭证。 */
    public Credential open(long actorId, long id) {
        requirePermission(actorId, COMMISSION);
        requirePermission(actorId, MALL_REGISTER);
        String target = Long.toString(id);
        system.appendAudit(actorId, "OPEN_MALL_APPLICATION", target, "STARTED");
        try {
            Credential result = system.writeInTransaction(() -> {
                MallApplication row = load(id, true);
                if (row.status() == Status.OPENED) {
                    system.appendAudit(actorId, "OPEN_MALL_APPLICATION", target, "SUCCESS");
                    return new Credential(row.mallId(), null);
                }
                requireState(row, Status.PENDING_OPEN);
                if (!row.commissionPassed()) {
                    throw new OpsException(OpsError.CONFLICT, "联调验证通过后才可开通商城");
                }

                // 核心使用稳定申请标识关联登记结果。本地提交失败时可重试核对，且只会签发一次。
                Credential issued;
                try {
                    issued = core.registerMallApplication(row.registrationId(), row.mallId(), row.name(), row.callbackUrl());
                } catch (OpsException failure) {
                    if (failure.getError() != OpsError.MALL_IDENTIFIER_TAKEN) throw failure;
                    save(row, row.transition(Status.REJECTED, failure.getMessage(), false, row.commissionNote(), Instant.now()));
                    return null;
                }
                save(row, row.transition(Status.OPENED, null, true, row.commissionNote(), Instant.now()));
                system.appendAudit(actorId, "OPEN_MALL_APPLICATION", target, "SUCCESS");
                return issued;
            });
            if (result == null) throw new OpsException(OpsError.MALL_IDENTIFIER_TAKEN);
            return result;
        } catch (OpsException failure) {
            auditOpenFailure(actorId, target, failure);
            throw failure;
        } catch (RuntimeException failure) {
            OpsException uncertain = new OpsException(OpsError.CORE_WRITE_UNCERTAIN,
                    "开通结果待核对，请重新发起开通以确认结果");
            auditOpenFailure(actorId, target, uncertain);
            throw uncertain;
        }
    }

    private void auditOpenFailure(long actorId, String target, OpsException failure) {
        String outcome = failure.getError() == OpsError.CORE_WRITE_UNCERTAIN ? "UNKNOWN" : "FAILED";
        try {
            system.appendAudit(actorId, "OPEN_MALL_APPLICATION", target, outcome);
        } catch (RuntimeException auditFailure) {
            failure.addSuppressed(auditFailure);
        }
    }

    private MallApplication change(long actorId, long id, Status expected, String action,
                                   UnaryOperator<MallApplication> transition) {
        requirePermission(actorId, REVIEW);
        return system.writeInTransaction(() -> {
            MallApplication current = load(id, true);
            requireState(current, expected);
            MallApplication updated = save(current, transition.apply(current));
            system.appendAudit(actorId, action, Long.toString(id), "SUCCESS");
            return updated;
        });
    }

    private MallApplication save(MallApplication current, MallApplication updated) {
        if (!repository.update(updated, current.status())) {
            throw new OpsException(OpsError.CONFLICT, "申请状态已变更，请刷新后重试");
        }
        return updated;
    }

    private MallApplication load(long id, boolean lock) {
        if (id <= 0) {
            throw new OpsException(OpsError.INVALID_PARAMETER);
        }
        return repository.find(id, lock).orElseThrow(() -> new OpsException(OpsError.NOT_FOUND));
    }

    private MallApplication requireOwner(MallApplication application, String applicantId) {
        if (!application.applicantId().equals(applicantId)) {
            throw new OpsException(OpsError.NOT_FOUND);
        }
        return application;
    }

    private void requireState(MallApplication application, Status expected) {
        if (application.status() != expected) {
            throw new OpsException(OpsError.CONFLICT, "当前申请状态无法执行此操作");
        }
    }

    private void requirePermission(long actorId, String code) {
        if (system.permissions(actorId).stream().noneMatch(grant -> code.equals(grant.code()))) {
            throw new OpsException(OpsError.FORBIDDEN);
        }
    }

    private MallApplication fromDetails(long id, String registrationId, String applicantId,
                                        Details data, Instant created, Instant updated) {
        return new MallApplication(id, registrationId, applicantId, data.mallId(), data.name().strip(),
                data.callbackUrl(), data.contactName().strip(), data.contactInfo().strip(), Status.PENDING_REVIEW,
                null, false, null, created, updated);
    }

    private void validate(String applicantId, Details data) {
        if (!validText(applicantId, 128) || data == null || data.mallId() == null
                || !MALL_ID.matcher(data.mallId()).matches() || !validText(data.name(), 100)
                || !validText(data.contactName(), 100) || !validText(data.contactInfo(), 200)
                || !validCallback(data.callbackUrl())) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "请核对商城资料、联系人和 HTTPS 回调地址");
        }
    }

    private boolean validCallback(String address) {
        if (!validText(address, 2048)) {
            return false;
        }
        try {
            URI uri = URI.create(address);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getPort() != 0 && uri.getPort() <= 65535 && uri.getRawUserInfo() == null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (IllegalArgumentException failure) {
            return false;
        }
    }

    private boolean validText(String text, int max) {
        return text != null && !text.isBlank() && text.length() <= max
                && text.codePoints().noneMatch(Character::isISOControl);
    }

    /** 申请人可填写的商城资料。 */
    public record Details(String mallId, String name, String callbackUrl, String contactName, String contactInfo) {
    }
}
