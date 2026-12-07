package groupbuy.ops.domain.campaign;

import groupbuy.ops.domain.configuration.CoreConfigurationPort;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/** 管理大促规则、开放范围和发布状态。 */
@Service
public class CampaignService {
    public static final String LIST = "campaign:list";
    public static final String WRITE = "campaign:write";
    public static final String REVIEW = "campaign:review";

    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private final CampaignRepository repository;
    private final CoreConfigurationPort core;
    private final SystemRepository audit;

    public CampaignService(CampaignRepository repository, CoreConfigurationPort core, SystemRepository audit) {
        this.repository = repository;
        this.core = core;
        this.audit = audit;
    }

    /** 返回按活动编号分页的大促。商城端仅返回报名窗口内可见的大促。 */
    public List<Campaign> list(long afterId, int limit, String mallId) {
        validatePage(afterId, limit);
        if (mallId != null) requireEnabledMall(mallId);
        return repository.list(afterId, limit, mallId, Instant.now());
    }

    /** 返回活动配置或不存在错误。 */
    public Campaign detail(long id) {
        return require(id, false);
    }

    /** 保存草稿，活动开放范围仅可包含已开通商城。 */
    @Transactional
    public Campaign save(long actor, Long id, Campaign.Draft draft) {
        Campaign.Draft normalized = validate(draft);
        requireEnabledMalls(normalized.mallIds());
        if (id == null) {
            long createdId = repository.create(normalized);
            record(actor, "CREATE_CAMPAIGN", createdId);
            return require(createdId, false);
        }
        Campaign current = require(id, true);
        if (current.status() != Campaign.Status.DRAFT) throw new OpsException(OpsError.CONFLICT);
        repository.update(id, normalized);
        record(actor, "UPDATE_CAMPAIGN", id);
        return require(id, false);
    }

    /** 发布规则，或结束已发布活动并由任务停止其商品开团。 */
    @Transactional
    public Campaign changeStatus(long actor, long id, Campaign.Status next) {
        Campaign current = require(id, true);
        if (current.status() == next || next == Campaign.Status.ENDED && current.status() == Campaign.Status.ENDING) {
            return current;
        }
        if (next == Campaign.Status.PUBLISHED) {
            if (current.status() != Campaign.Status.DRAFT || !current.draft().registrationEnd().isAfter(Instant.now())) {
                throw new OpsException(OpsError.CONFLICT);
            }
            requireEnabledMalls(current.draft().mallIds());
        } else if (next != Campaign.Status.ENDED || current.status() != Campaign.Status.PUBLISHED) {
            throw new OpsException(OpsError.CONFLICT);
        }
        Campaign.Status stored = next == Campaign.Status.ENDED && repository.hasPublishedProducts(id)
                ? Campaign.Status.ENDING : next;
        repository.updateStatus(id, stored);
        record(actor, next == Campaign.Status.PUBLISHED ? "PUBLISH_CAMPAIGN" : "END_CAMPAIGN", id);
        return new Campaign(id, current.draft(), stored);
    }

    Campaign require(long id, boolean lock) {
        if (id <= 0) throw new OpsException(OpsError.INVALID_PARAMETER);
        Campaign campaign = repository.find(id, lock);
        if (campaign == null) throw new OpsException(OpsError.NOT_FOUND);
        return campaign;
    }

    private void requireEnabledMall(String mallId) {
        requireEnabledMalls(List.of(mallId));
    }

    private void requireEnabledMalls(List<String> mallIds) {
        if (mallIds.stream().anyMatch(mallId -> mallId == null || !MALL_ID.matcher(mallId).matches())) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "商城编号不合法");
        }
        var remaining = new HashSet<>(mallIds);
        String cursor = "";
        while (!remaining.isEmpty()) {
            List<CoreConfigurationPort.Mall> page = core.listMalls(cursor, 100);
            for (CoreConfigurationPort.Mall mall : page) {
                if (mall.enabled()) remaining.remove(mall.mallId());
            }
            if (remaining.isEmpty() || page.size() < 100) break;
            String next = page.get(page.size() - 1).mallId();
            if (next.compareTo(cursor) <= 0) throw new OpsException(OpsError.CORE_UNAVAILABLE);
            cursor = next;
            String last = cursor;
            if (remaining.stream().anyMatch(mallId -> mallId.compareTo(last) <= 0)) break;
        }
        if (!remaining.isEmpty()) throw new OpsException(OpsError.CONFLICT, "开放范围包含未开通商城");
    }

    static void validatePage(long afterId, int limit) {
        if (afterId < 0 || limit < 1 || limit > 100) throw new OpsException(OpsError.INVALID_PARAMETER);
    }

    static boolean validText(String value, int max) {
        return value != null && !value.isBlank() && value.length() <= max
                && value.codePoints().noneMatch(Character::isISOControl);
    }

    private void record(long actor, String action, long id) {
        audit.appendAudit(actor, action, Long.toString(id), "SUCCESS");
    }

    private Campaign.Draft validate(Campaign.Draft d) {
        if (d == null || !validText(d.name(), 64) || d.mallIds() == null || d.mallIds().isEmpty()
                || d.mallIds().size() > 100 || d.mallIds().stream().anyMatch(Objects::isNull) || new HashSet<>(d.mallIds()).size() != d.mallIds().size()
                || d.registrationStart() == null || d.registrationEnd() == null || d.startTime() == null || d.endTime() == null
                || !millis(d.registrationStart()).isBefore(millis(d.registrationEnd())) || d.registrationEnd().isAfter(d.startTime())
                || !millis(d.startTime()).isBefore(millis(d.endTime())) || d.targetCount() == null || d.targetCount() < 2
                || d.targetCount() > 10000 || d.validMinutes() == null || d.validMinutes() < 1 || d.validMinutes() > 10080
                || d.rules() != null && d.rules().length() > 2000) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "请检查活动名称、开放商城、时间和拼团规则");
        }
        return new Campaign.Draft(d.name().strip(), List.copyOf(d.mallIds()), millis(d.registrationStart()), millis(d.registrationEnd()),
                millis(d.startTime()), millis(d.endTime()), d.targetCount(), d.validMinutes(), d.rules() == null ? "" : d.rules().strip());
    }

    private static Instant millis(Instant time) {
        return time.truncatedTo(ChronoUnit.MILLIS);
    }
}
