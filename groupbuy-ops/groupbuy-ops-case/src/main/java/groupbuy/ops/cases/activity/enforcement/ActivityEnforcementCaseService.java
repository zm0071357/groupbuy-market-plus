package groupbuy.ops.cases.activity.enforcement;

import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.activity.campaign.adapter.port.ICampaignCorePort;
import groupbuy.ops.domain.activity.campaign.adapter.port.ShopCampaignCorePort;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ICampaignRepository;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ShopCampaignEnrollmentRepository;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.CampaignStatus;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.Submission;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.SubmissionStatus;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Enrollment;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Status;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopDailyCorePort;
import groupbuy.ops.domain.activity.daily.adapter.repository.ShopDailyRepository;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.enforcement.adapter.repository.ActivityEnforcementRepository;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.*;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.requireOperator;

/** 平台运营处置待开场或在售的日常活动和大促商品。 */
@Slf4j
@Service
public class ActivityEnforcementCaseService {
    private static final String TAKE_DOWN_REASON = "平台违规下架";
    private final ActivityEnforcementRepository repository;
    private final ShopDailyRepository daily;
    private final ShopCampaignEnrollmentRepository campaign;
    private final ShopDailyCorePort dailyCore;
    private final ShopCampaignCorePort campaignCore;
    private final ICampaignRepository legacyCampaign;
    private final ICampaignCorePort legacyCore;
    private final Clock clock;

    @Autowired
    public ActivityEnforcementCaseService(ActivityEnforcementRepository repository, ShopDailyRepository daily,
                                          ShopCampaignEnrollmentRepository campaign, ShopDailyCorePort dailyCore,
                                          ShopCampaignCorePort campaignCore, ICampaignRepository legacyCampaign,
                                          ICampaignCorePort legacyCore) {
        this(repository, daily, campaign, dailyCore, campaignCore, legacyCampaign, legacyCore, Clock.systemUTC());
    }

    ActivityEnforcementCaseService(ActivityEnforcementRepository repository, ShopDailyRepository daily,
                                   ShopCampaignEnrollmentRepository campaign, ShopDailyCorePort dailyCore,
                                   ShopCampaignCorePort campaignCore, ICampaignRepository legacyCampaign,
                                   ICampaignCorePort legacyCore, Clock clock) {
        this.repository = repository;
        this.daily = daily;
        this.campaign = campaign;
        this.dailyCore = dailyCore;
        this.campaignCore = campaignCore;
        this.legacyCampaign = legacyCampaign;
        this.legacyCore = legacyCore;
        this.clock = clock;
    }

    /** 查询可处置活动及历史处置结果。 */
    public Page list(SessionIdentityVO operator, String mallId, String merchantId, Type type,
                     String keyword, int page, int size) {
        requireOperator(operator);
        if (page < 1 || page > 1000 || size < 1 || size > 100
                || mallId != null && !validMallId(mallId)
                || merchantId != null && !validText(merchantId, 128)
                || keyword != null && !validText(keyword, 128)) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        var rows = repository.list(operator.platform(), mallId, merchantId, type, keyword, now(), (page - 1) * size, size + 1);
        return new Page(rows.stream().limit(size).toList(), rows.size() > size);
    }

    /** 将原状态和运营决定持久化，再向核心发出幂等处置请求。 */
    public View takedown(SessionIdentityVO operator, Key key, String reason) {
        requireOperator(operator);
        validateKey(key);
        if (reason == null || reason.isBlank() || reason.codePointCount(0, reason.length()) > 500
                || reason.codePoints().anyMatch(ch -> Character.isISOControl(ch) && ch != '\n' && ch != '\r')) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请填写不超过 500 字的下架原因");
        }
        if (!repository.mallBelongsToPlatform(operator.platform(), key.mallId())) {
            throw missing();
        }
        List<Takedown> requests;
        try {
            if (key.directActivity()) {
                requests = List.of(repository.withDecision(() -> beginDirect(operator.id(), key, reason.strip())));
            } else if (key.type() == Type.CAMPAIGN_SKU) {
                requests = repository.withDecision(() -> beginCampaign(operator.id(), key, reason.strip()));
            } else {
                requests = List.of(daily.withShopLock(key.mallId(), key.merchantId(), () -> repository.find(key)
                        .orElseGet(() -> beginDaily(operator.id(), key, reason.strip()))));
            }
        } catch (ShopSsoException failure) {
            // 店铺关联锁未命中时，平台接口按目标不存在处理。
            if (failure.isAuthorizationRejection()) {
                throw missing();
            }
            throw failure;
        }
        requests.stream().filter(request -> request.completedAt() == null).forEach(this::advance);
        return repository.view(key).orElseThrow(ActivityEnforcementCaseService::missing);
    }

    /** 从数据库恢复未确认的关停任务。 */
    public void retryPending() {
        for (var row : repository.due(now(), 20)) {
            try {
                advance(row);
            } catch (RuntimeException failure) {
                log.warn("平台下架重试未完成 mallId={} targetId={} errorType={}",
                        row.key().mallId(), row.key().id(), failure.getClass().getSimpleName());
            }
        }
    }

    private Takedown beginDaily(long operatorId, Key key, String reason) {
        Instant at = now();
        var row = daily.findForUpdate(key.mallId(), key.merchantId(), key.id())
                .orElseThrow(ActivityEnforcementCaseService::missing);
        if (!at.isBefore(row.spec().endTime()) || switch (row.status()) {
            case SCHEDULED, ACTIVATING, ACTIVE -> false;
            default -> true;
        }) {
            throw conflict();
        }
        if (!daily.replace(row, row.move(ShopDailyActivity.Status.ENDING, row.activityId(), TAKE_DOWN_REASON, null))) {
            throw conflict();
        }
        return register(operatorId, key, null, reason, at);
    }

    private Takedown beginDirect(long operatorId, Key key, String reason) {
        Instant at = now();
        boolean eligible = repository.lockDirectActivity(key, at);
        return repository.find(key).orElseGet(() -> {
            if (!eligible) {
                throw missing();
            }
            return register(operatorId, key, null, reason, at);
        });
    }

    private List<Takedown> beginCampaign(long operatorId, Key key, String reason) {
        // 与新旧商城大促提交和审核共享这一行锁，整个 SKU 的下架决定一次提交。
        var event = legacyCampaign.find(key.mallId(), key.campaignId(), true);
        if (event == null) {
            throw missing();
        }
        var previous = repository.find(key);
        if (previous.isPresent()) {
            return List.of(previous.get());
        }
        Instant at = now();
        if (event.status() != CampaignStatus.PUBLISHED || !at.isBefore(event.draft().endAt())) {
            throw conflict();
        }

        List<Takedown> decisions = new ArrayList<>(2);
        if (key.legacySubmission()) {
            var legacy = legacyRow(key, true);
            if (!eligible(legacy)) {
                throw conflict();
            }
            String skuId = legacy.offer().goodsId();
            decisions.add(beginLegacy(operatorId, key, legacy, skuId, reason, at));
            campaign.findSku(key.mallId(), key.merchantId(), key.campaignId(), skuId)
                    .flatMap(row -> campaign.findForUpdate(key.mallId(), key.merchantId(), key.campaignId(), row.id()))
                    .filter(row -> eligible(row) || row.status() == Status.ENDING)
                    .ifPresent(row -> decisions.add(beginEnrollment(operatorId, enrollmentKey(row), row, reason, at)));
        } else {
            var row = campaign.findForUpdate(key.mallId(), key.merchantId(), key.campaignId(), key.submissionId())
                    .orElseThrow(ActivityEnforcementCaseService::missing);
            if (!eligible(row)) {
                throw conflict();
            }
            decisions.add(beginEnrollment(operatorId, key, row, reason, at));
            var legacy = legacyCampaign.findScopedSkuForUpdate(
                    key.mallId(), key.merchantId(), key.campaignId(), row.skuId());
            if (legacy != null && (eligible(legacy) || legacy.status() == SubmissionStatus.OFFLINE && legacy.needsOffline())) {
                var legacyKey = new Key(Type.CAMPAIGN_SKU, "legacy-" + legacy.id(), key.campaignId(),
                        key.mallId(), key.merchantId());
                decisions.add(beginLegacy(operatorId, legacyKey, legacy, row.skuId(), reason, at));
            }
        }
        return decisions;
    }

    private static boolean eligible(Enrollment row) {
        return switch (row.status()) {
            case APPROVED, WAITING_VERIFICATION, ACTIVE -> true;
            default -> false;
        };
    }

    private static boolean eligible(Submission row) {
        return row.status() == SubmissionStatus.APPROVED || row.status() == SubmissionStatus.ACTIVE;
    }

    private Takedown beginEnrollment(long operatorId, Key key, Enrollment row, String reason, Instant at) {
        if (!campaign.replace(row, row.beginPlatformTakedown(TAKE_DOWN_REASON))) {
            throw conflict();
        }
        return register(operatorId, key, row.skuId(), reason, at);
    }

    private Takedown beginLegacy(long operatorId, Key key, Submission row, String skuId, String reason, Instant at) {
        if (!legacyCampaign.transition(row, SubmissionStatus.OFFLINE, TAKE_DOWN_REASON, row.activityId(), true, at)) {
            throw conflict();
        }
        return register(operatorId, key, skuId, reason, at);
    }

    private static Key enrollmentKey(Enrollment row) {
        return new Key(Type.CAMPAIGN_SKU, Long.toString(row.id()), row.campaignId(), row.mallId(), row.merchantId());
    }

    private Takedown register(long operatorId, Key key, String skuId, String reason, Instant at) {
        var request = new Takedown(key, skuId, operatorId, reason, at, null);
        repository.register(request);
        return request;
    }

    private void advance(Takedown request) {
        Key key = request.key();
        Instant at = now();
        Instant lease = at.plusSeconds(60);
        if (!repository.claim(key, at, lease)) {
            return;
        }
        try {
            if (key.directActivity()) {
                dailyCore.endDirect(key.mallId(), key.merchantId(), key.directActivityId(), true);
            } else if (key.type() == Type.DAILY) {
                closeDaily(key);
            } else if (key.legacySubmission()) {
                closeLegacy(key);
            } else {
                closeCampaign(key);
            }
            repository.complete(key, request.operatorId(), now());
        } catch (RuntimeException failure) {
            try {
                repository.retry(key, lease, now().plusSeconds(15));
            } catch (RuntimeException retryFailure) {
                // 调度写回失败时，领取租约到期后仍可继续处理。
                log.warn("平台下架重试预约未完成 mallId={} targetId={} errorType={}",
                        key.mallId(), key.id(), retryFailure.getClass().getSimpleName());
            }
            log.warn("平台下架待确认 mallId={} targetId={} errorType={}",
                    key.mallId(), key.id(), failure.getClass().getSimpleName());
        }
    }

    private void closeDaily(Key key) {
        var row = dailyRow(key);
        dailyCore.end(row, true);
        if (row.status() == ShopDailyActivity.Status.ENDED) {
            return;
        }
        if (!daily.replace(row, row.move(ShopDailyActivity.Status.ENDED, row.activityId(), TAKE_DOWN_REASON, null))) {
            throw conflict();
        }
    }

    private void closeCampaign(Key key) {
        var row = campaignRow(key);
        campaignCore.stop(row, true);
        if (row.status() == Status.OFFLINE) {
            return;
        }
        if (!campaign.replace(row, row.move(Status.OFFLINE, TAKE_DOWN_REASON, row.activityId(), null))) {
            throw conflict();
        }
    }

    private void closeLegacy(Key key) {
        var row = legacyRow(key, false);
        if (row.status() != SubmissionStatus.OFFLINE) {
            throw conflict();
        }
        legacyCore.offline(row.id(), true);
        if (!row.needsOffline()) {
            return;
        }
        if (!legacyCampaign.transition(row, SubmissionStatus.OFFLINE, TAKE_DOWN_REASON, row.activityId(), false, null)) {
            throw conflict();
        }
    }

    private Submission legacyRow(Key key, boolean lock) {
        var row = legacyCampaign.findSubmission(key.mallId(), key.campaignId(), key.submissionId(), lock);
        if (row == null || !key.merchantId().equals(row.merchantId())) {
            throw missing();
        }
        return row;
    }

    private ShopDailyActivity dailyRow(Key key) {
        return daily.find(key.mallId(), key.merchantId(), key.id()).orElseThrow(ActivityEnforcementCaseService::missing);
    }

    private Enrollment campaignRow(Key key) {
        return campaign.find(key.mallId(), key.merchantId(), key.campaignId(), key.submissionId())
                .orElseThrow(ActivityEnforcementCaseService::missing);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    private static void validateKey(Key key) {
        if (key == null || key.type() == null || key.id() == null
                || !validMallId(key.mallId()) || !validText(key.merchantId(), 128)) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        if (key.type() == Type.DAILY && (key.campaignId() != null
                || !(key.directActivity() ? positiveDirectId(key)
                : key.id().matches("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}")))
                || key.type() == Type.CAMPAIGN_SKU && (key.campaignId() == null || key.campaignId() <= 0
                || !positiveSubmissionId(key))) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    private static boolean positiveDirectId(Key key) {
        try {
            long id = key.directActivityId();
            return id > 0 && key.id().equals("direct-" + id);
        } catch (NumberFormatException failure) {
            return false;
        }
    }

    private static boolean positiveSubmissionId(Key key) {
        try {
            long id = key.submissionId();
            String canonical = key.legacySubmission() ? "legacy-" + id : Long.toString(id);
            return id > 0 && key.id().equals(canonical);
        } catch (NumberFormatException failure) {
            return false;
        }
    }

    private static boolean validMallId(String value) {
        return value != null && value.matches("[a-z0-9][a-z0-9_-]{0,31}");
    }

    private static boolean validText(String value, int limit) {
        return value != null && !value.isBlank() && value.codePointCount(0, value.length()) <= limit
                && value.codePoints().noneMatch(Character::isISOControl);
    }

    private static OpsException conflict() {
        return new OpsException(OpsErrorCodeEnum.CONFLICT, "活动状态已变化，请刷新后重试");
    }

    private static OpsException missing() {
        return new OpsException(OpsErrorCodeEnum.NOT_FOUND, "活动或处置记录不存在");
    }
}
