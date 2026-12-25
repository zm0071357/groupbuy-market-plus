package groupbuy.ops.cases.activity.daily;

import groupbuy.ops.domain.activity.campaign.adapter.port.CampaignSkuReservationPort;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity.Spec;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopDailyCorePort;
import groupbuy.ops.domain.activity.daily.adapter.repository.ShopDailyRepository;
import groupbuy.ops.domain.activity.daily.service.ShopDailyRules;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.mall.catalog.adapter.port.AudienceTagValidationPort;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity.Status.*;

/** 编排本店日常活动的选品、草稿、排期、生效和提前结束。 */
@Service
@MerchantFeatureComponent
public class ShopDailyCaseService {
    private static final int LEASE_SECONDS = 60;
    private static final int RETRY_SECONDS = 30;
    private final ShopDailyRepository repository;
    private final ShopSkuPort catalog;
    private final ShopDailyCorePort core;
    private final CampaignSkuReservationPort campaignReservations;
    private final MallGameplayRepository gameplay;
    private final AudienceTagValidationPort audienceTags;
    private final Clock clock;

    @Autowired
    public ShopDailyCaseService(ShopDailyRepository repository, ShopSkuPort catalog, ShopDailyCorePort core,
                                CampaignSkuReservationPort campaignReservations, MallGameplayRepository gameplay,
                                AudienceTagValidationPort audienceTags) {
        this(repository, catalog, core, campaignReservations, gameplay, audienceTags, Clock.systemUTC());
    }

    ShopDailyCaseService(ShopDailyRepository repository, ShopSkuPort catalog, ShopDailyCorePort core,
                         CampaignSkuReservationPort campaignReservations, MallGameplayRepository gameplay,
                         AudienceTagValidationPort audienceTags, Clock clock) {
        this.repository = repository;
        this.catalog = catalog;
        this.core = core;
        this.campaignReservations = campaignReservations;
        this.gameplay = gameplay;
        this.audienceTags = audienceTags;
        this.clock = clock;
    }

    /** 按当前商城授权查询本店可选 SKU。 */
    public ShopSkuPort.Page search(ShopWorkspaceSession shop, String keyword, String cursor, int limit) {
        requireManager(shop);
        return catalog.search(shop.mallId(), shop.grant().externalShopId(), keyword, cursor, limit);
    }

    /** 查询本店当前可用的日常玩法和辅助算价方式。 */
    public MallGameplay activityPolicy(ShopWorkspaceSession shop) {
        requireManager(shop);
        return gameplay.effective(shop.mallId());
    }

    /** 分页读取本店草稿、排期和已开场的日常活动。 */
    public Page list(ShopWorkspaceSession shop, int page, int size) {
        var rows = repository.list(shop.mallId(), shop.merchantId(), (page - 1) * size, size + 1);
        return new Page(rows.stream().limit(size).toList(), page, size, rows.size() > size);
    }

    /** 读取同店活动，归属外活动按不存在处理。 */
    public ShopDailyActivity detail(ShopWorkspaceSession shop, String id) {
        return repository.find(shop.mallId(), shop.merchantId(), id)
                .orElseThrow(() -> new ShopSsoException(404, "SHOP_DAILY_NOT_FOUND", "本店活动不存在"));
    }

    /** 按商城当前商品信息和规则创建草稿，保存最终价格。 */
    public ShopDailyActivity create(ShopWorkspaceSession shop, Spec spec) {
        requireManager(shop);
        ShopDailyRules.validateShape(spec);
        var quote = quote(shop, spec.skuId());
        validate(spec, quote, quote.sku().originalPrice());
        requireFuture(spec);
        var created = new ShopDailyActivity(UUID.randomUUID().toString(), shop.mallId(), shop.merchantId(),
                shop.grant().externalShopId(), 1, DRAFT, spec, quote.sku().name(), quote.sku().originalPrice(),
                null, null, null, null);
        return gameplay.withCurrent(shop.mallId(), policy -> {
            requireGameplay(policy, spec);
            validateAudienceTags(shop.mallId(), spec.requiredAudienceTagIds(), false);
            repository.insert(created);
            return created;
        });
    }

    /** 一次保存完整的新配置，失败时不改变原排期。 */
    public ShopDailyActivity edit(ShopWorkspaceSession shop, String id, long version, Spec spec) {
        return edit(shop, id, version, spec, true);
    }

    /** 明确提交空标签列表才能清除既有的多标签配置。 */
    public ShopDailyActivity edit(ShopWorkspaceSession shop, String id, long version, Spec spec, boolean audienceProvided) {
        requireManager(shop);
        var current = detail(shop, id);
        requireEditable(current, version);
        if (!audienceProvided && current.spec().requiredAudienceTagIds().size() > 1) {
            throw conflict("请明确提交活动人群标签，清除标签时请传入空列表");
        }
        ShopDailyRules.validateShape(spec);
        var quote = quote(shop, spec.skuId());
        validate(spec, quote, quote.sku().originalPrice());
        if (current.status() == SCHEDULED) {
            ensureNoCoreOverlap(shop, spec);
        }
        return gameplay.withCurrent(shop.mallId(), policy -> {
            requireGameplay(policy, spec);
            return repository.withShopLock(shop.mallId(), shop.merchantId(), () -> {
                var previous = detail(shop, id);
                requireEditable(previous, version);
                requireFuture(spec);
                if (!previous.spec().requiredAudienceTagIds().equals(spec.requiredAudienceTagIds())
                        || !previous.spec().audienceTagMatchMode().equals(spec.audienceTagMatchMode())) {
                    validateAudienceTags(shop.mallId(), spec.requiredAudienceTagIds(), previous.status() == SCHEDULED);
                }
                var revised = previous.revise(spec, quote.sku().name(), quote.sku().originalPrice());
                if (revised.status() == SCHEDULED) {
                    ensureNoOverlap(revised);
                }
                return replace(previous, revised);
            });
        });
    }

    /** 发布草稿或重新排期，保留最后一次成功保存的商品原价和最终价格。 */
    public ShopDailyActivity publish(ShopWorkspaceSession shop, String id, long version) {
        requireManager(shop);
        var current = detail(shop, id);
        requireVersion(current, version);
        if (current.status() != DRAFT && current.status() != RESCHEDULE_REQUIRED && current.status() != FAILED) {
            throw conflict("当前状态无法发布");
        }
        Quote quote = quote(shop, current.spec().skuId());
        validate(current.spec(), quote, current.originalPrice());
        ensureNoCoreOverlap(shop, current.spec());
        return gameplay.withCurrent(shop.mallId(), policy -> {
            requireGameplay(policy, current.spec());
            return repository.withShopLock(shop.mallId(), shop.merchantId(), () -> {
                var previous = detail(shop, id);
                requireVersion(previous, version);
                requireFuture(previous.spec());
                validateAudienceTags(shop.mallId(), previous.spec().requiredAudienceTagIds(), true);
                var revised = previous.schedule();
                ensureNoOverlap(revised);
                return replace(previous, revised);
            });
        });
    }

    /** 提前结束已在售活动，核心结果未知时由定时任务继续处理。 */
    public ShopDailyActivity end(ShopWorkspaceSession shop, String id, long version) {
        requireManager(shop);
        var previous = detail(shop, id);
        requireVersion(previous, version);
        if (previous.status() != ACTIVE || !clock.instant().isBefore(previous.spec().endTime())) {
            throw conflict("该活动当前无法提前结束");
        }
        var ending = replace(previous, previous.move(ENDING, previous.activityId(), null, clock.instant()));
        advance(ending);
        return detail(shop, id);
    }

    /** 领取并推进一个已到期的活动，所有外部调用均在数据库事务外执行。 */
    public void advance(ShopDailyActivity row) {
        Instant now = clock.instant();
        if (row.nextAttemptAt() == null || row.nextAttemptAt().isAfter(now)) {
            return;
        }
        if (row.status() == ACTIVE) {
            repository.replace(row, row.move(ENDED, row.activityId(), null, null));
            return;
        }
        if (row.status() != SCHEDULED && row.status() != ACTIVATING && row.status() != ENDING) {
            return;
        }
        var claimed = row.move(row.status() == ENDING ? ENDING : ACTIVATING, row.activityId(),
                row.reason(), now.plusSeconds(LEASE_SECONDS));
        if (!repository.replace(row, claimed)) {
            return;
        }
        try {
            if (claimed.status() == ENDING) {
                core.end(claimed);
                repository.replace(claimed, claimed.move(ENDED, claimed.activityId(), null, null));
            } else {
                open(claimed);
            }
        } catch (ShopSsoException failure) {
            if (claimed.status() == ACTIVATING && failure.status() < 500) {
                var target = failure.status() == 403 ? RESCHEDULE_REQUIRED : FAILED;
                repository.replace(claimed, claimed.move(target, null, failure.getMessage(), null));
            } else {
                repository.replace(claimed, claimed.move(claimed.status(), claimed.activityId(), failure.getMessage(),
                        clock.instant().plusSeconds(RETRY_SECONDS)));
            }
        }
    }

    private void open(ShopDailyActivity claimed) {
        var existing = core.find(claimed);
        if (existing.isPresent()) {
            markOpened(claimed, existing.get());
            return;
        }
        if (!clock.instant().isBefore(claimed.spec().endTime())) {
            core.end(claimed);
            repository.replace(claimed, claimed.move(FAILED, null, "排期已结束，请重新安排活动时间", null));
            return;
        }
        var verification = catalog.verify(claimed.mallId(), claimed.externalShopId(), List.of(claimed.spec().skuId()));
        if (ShopDailyRules.missedOpening(claimed.spec().startTime(), verification.shopEligibility(),
                verification.shopEligibilityChangedAt())) {
            core.end(claimed);
            repository.replace(claimed, claimed.move(RESCHEDULE_REQUIRED, null, "店铺在原定开场时间未具备拼团资格，请重新排期", null));
            return;
        }
        try {
            sellable(verification, claimed.spec().skuId());
        } catch (ShopSsoException failure) {
            if (failure.status() == 400) {
                core.end(claimed);
            }
            throw failure;
        }
        if (!clock.instant().isBefore(claimed.spec().endTime())) {
            core.end(claimed);
            repository.replace(claimed, claimed.move(FAILED, null, "排期已结束，请重新安排活动时间", null));
            return;
        }
        markOpened(claimed, core.open(claimed));
    }

    private void markOpened(ShopDailyActivity source, String activityId) {
        boolean stillOpen = clock.instant().isBefore(source.spec().endTime());
        repository.replace(source, source.move(stillOpen ? ACTIVE : ENDED, activityId, null,
                stillOpen ? source.spec().endTime() : null));
    }

    private Quote quote(ShopWorkspaceSession shop, String skuId) {
        var verification = catalog.verify(shop.mallId(), shop.grant().externalShopId(), List.of(skuId));
        if (!"ACTIVE".equals(verification.shopEligibility())) {
            throw ShopSsoException.shopSuspended();
        }
        return new Quote(verification, sellable(verification, skuId));
    }

    private static ShopSkuPort.Sku sellable(ShopSkuPort.Verification verification, String skuId) {
        var item = verification.items().stream().filter(sku -> skuId.equals(sku.skuId())).findFirst()
                .orElseThrow(ShopDailyCaseService::retrySku);
        if ("RETRY".equals(item.status())) {
            throw retrySku();
        }
        if (!"SELLABLE".equals(item.status())) {
            throw ShopDailyRules.invalid("商品已下架、不存在或不属于本店");
        }
        return item;
    }

    private void validateAudienceTags(String mallId, List<String> tagIds, boolean publishing) {
        try {
            audienceTags.validate(mallId, tagIds, true, publishing);
        } catch (MerchantException failure) {
            throw ShopDailyRules.invalid(failure.getMessage());
        }
    }

    private static void requireGameplay(MallGameplay policy, Spec spec) {
        if (!policy.allows(spec.playType())) {
            throw ShopDailyRules.invalid("当前商城未开放此拼团玩法");
        }
    }

    private static void validate(Spec spec, Quote quote, java.math.BigDecimal originalPrice) {
        ShopDailyRules.validate(spec, originalPrice, quote.verification().allowedPlayTypes(),
                quote.verification().minimumDiscountRatio(), quote.verification().maximumDiscountAmount());
    }

    private void requireEditable(ShopDailyActivity activity, long version) {
        requireVersion(activity, version);
        if (activity.status() == SCHEDULED) {
            requireFuture(activity.spec());
        } else if (activity.status() != DRAFT && activity.status() != RESCHEDULE_REQUIRED && activity.status() != FAILED) {
            throw conflict("活动已开场或正在处理，无法修改");
        }
    }

    private void requireFuture(Spec spec) {
        if (!clock.instant().isBefore(spec.startTime())) {
            throw ShopDailyRules.invalid("请设置晚于当前时间的开场时间");
        }
    }

    private void ensureNoCoreOverlap(ShopWorkspaceSession shop, Spec spec) {
        requireFuture(spec);
        if (core.overlaps(shop.mallId(), shop.merchantId(), spec)) {
            throw conflict("该 SKU 已有时段重叠的拼团活动");
        }
    }

    private void ensureNoOverlap(ShopDailyActivity activity) {
        var spec = activity.spec();
        if (repository.overlaps(activity) || campaignReservations.hasReservation(activity.mallId(),
                activity.merchantId(), spec.skuId(), spec.startTime(), spec.endTime())) {
            throw conflict("该 SKU 已有时段重叠的拼团活动");
        }
    }

    private static void requireManager(ShopWorkspaceSession shop) {
        if (!"ACTIVE".equals(shop.shopEligibility())) {
            throw ShopSsoException.shopSuspended();
        }
        if (!"MANAGE".equals(shop.permission())) {
            throw ShopSsoException.accessDenied();
        }
    }

    private static void requireVersion(ShopDailyActivity activity, long version) {
        if (activity.version() != version) {
            throw conflict("活动配置已变化，请刷新后重试");
        }
    }

    private ShopDailyActivity replace(ShopDailyActivity old, ShopDailyActivity next) {
        if (!repository.replace(old, next)) {
            throw conflict("活动配置已变化，请刷新后重试");
        }
        return next;
    }

    private static ShopSsoException conflict(String message) {
        return new ShopSsoException(409, "SHOP_DAILY_CONFLICT", message);
    }

    private static ShopSsoException retrySku() {
        return new ShopSsoException(503, "SHOP_SKU_SERVICE_UNAVAILABLE", "商城暂未返回可用的 SKU 复核结果");
    }

    private record Quote(ShopSkuPort.Verification verification, ShopSkuPort.Sku sku) {}

    /** 店铺日常活动列表分页。 */
    public record Page(List<ShopDailyActivity> items, int page, int size, boolean hasMore) {}
}
