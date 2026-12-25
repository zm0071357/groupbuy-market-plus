package groupbuy.ops.cases.activity.campaign;

import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.activity.campaign.service.CampaignRules;
import groupbuy.ops.domain.activity.campaign.adapter.port.CampaignSkuEnforcementPort;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ICampaignRepository;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ShopCampaignEnrollmentRepository;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopMallStatusPort;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopDailyCorePort;
import groupbuy.ops.domain.activity.daily.adapter.repository.ShopDailyRepository;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.*;
import static groupbuy.ops.domain.activity.campaign.service.ShopCampaignEnrollmentRules.*;

/** 以新版单店会话接入商城大促报名及原商城审核权限。 */
@MerchantFeatureComponent
@Service
public class ShopCampaignEnrollmentCase {
    private final ICampaignRepository campaigns;
    private final ShopCampaignEnrollmentRepository repository;
    private final ShopDailyRepository daily;
    private final ShopDailyCorePort dailyCore;
    private final ShopSkuPort catalog;
    private final IShopMallStatusPort mallStatus;
    private final ShopCampaignEnrollmentLifecycle lifecycle;
    private final MallGameplayRepository gameplay;
    private final CampaignSkuEnforcementPort enforcement;
    private final Clock clock;

    @Autowired
    public ShopCampaignEnrollmentCase(ICampaignRepository campaigns, ShopCampaignEnrollmentRepository repository,
                                      ShopDailyRepository daily, ShopDailyCorePort dailyCore, ShopSkuPort catalog,
                                      IShopMallStatusPort mallStatus, ShopCampaignEnrollmentLifecycle lifecycle, MallGameplayRepository gameplay,
                                      CampaignSkuEnforcementPort enforcement) {
        this(campaigns, repository, daily, dailyCore, catalog, mallStatus, lifecycle, gameplay, enforcement, Clock.systemUTC());
    }

    ShopCampaignEnrollmentCase(ICampaignRepository campaigns, ShopCampaignEnrollmentRepository repository,
                               ShopDailyRepository daily, ShopDailyCorePort dailyCore, ShopSkuPort catalog,
                               IShopMallStatusPort mallStatus, ShopCampaignEnrollmentLifecycle lifecycle,
                               MallGameplayRepository gameplay, CampaignSkuEnforcementPort enforcement, Clock clock) {
        this.campaigns = campaigns;
        this.repository = repository;
        this.daily = daily;
        this.dailyCore = dailyCore;
        this.catalog = catalog;
        this.mallStatus = mallStatus;
        this.lifecycle = lifecycle;
        this.gameplay = gameplay;
        this.enforcement = enforcement;
        this.clock = clock;
    }

    /** 店员可查看已公开活动，默认为报名窗口内的活动。 */
    public Page<CampaignCard> listCampaigns(ShopWorkspaceSession shop, String status, int page, int size) {
        boolean available = status == null || "available".equalsIgnoreCase(status);
        if (!available && !"all".equalsIgnoreCase(status)) {
            throw invalid("大促筛选不合法");
        }
        return pageResult(repository.campaigns(shop.mallId(), shop.merchantId(), available, clock.instant(),
                offset(page, size), size + 1), page, size);
    }

    /** 查看当前商城公开大促及本店已报名的商品数。 */
    public CampaignCard campaignDetail(ShopWorkspaceSession shop, long campaignId) {
        return new CampaignCard(visible(shop.mallId(), campaignId, false),
                repository.countForCampaign(shop.mallId(), shop.merchantId(), campaignId));
    }

    /** 当前员工只能查看当前店铺的报名。 */
    public Page<Enrollment> listShop(ShopWorkspaceSession shop, Long campaignId, int page, int size) {
        if (campaignId != null) {
            visible(shop.mallId(), campaignId, false);
        }
        return pageResult(repository.list(shop.mallId(), shop.merchantId(), campaignId, null, offset(page, size),
                size + 1), page, size);
    }

    /** 校验单店资格及报名窗口后，查询商城可信商品目录。 */
    public ShopSkuPort.Page search(ShopWorkspaceSession shop, long campaignId, String keyword, String cursor, int limit) {
        requireManager(shop);
        requireEnrollment(visible(shop.mallId(), campaignId, false), clock.instant());
        if (limit < 1 || limit > 100 || (keyword != null && keyword.codePointCount(0, keyword.length()) > 64)
                || (cursor != null && cursor.length() > 256)) {
            throw invalid("商品查询参数不合法");
        }
        return catalog.search(shop.mallId(), shop.grant().externalShopId(), keyword, cursor, limit);
    }

    /** 提交一个 SKU 的报价，更新待审核内容需提供当前记录版本。 */
    public Enrollment submit(ShopWorkspaceSession shop, long campaignId, EnrollmentInput input, Long expectedVersion) {
        requireManager(shop);
        Campaign initial = visible(shop.mallId(), campaignId, false);
        requireEnrollment(initial, clock.instant());
        if (input == null || !validSku(input.skuId())) {
            throw invalid("请选择本店可售 SKU");
        }
        var verification = catalog.verify(shop.mallId(), shop.grant().externalShopId(), List.of(input.skuId()));
        if (!"ACTIVE".equals(verification.shopEligibility())) {
            throw ShopSsoException.shopSuspended();
        }
        var sku = sku(verification, input.skuId());
        PriceSnapshot proposal = snapshot(initial, input, sku.name(), sku.originalPrice(), verification.allowedPlayTypes(),
                verification.minimumDiscountRatio(), verification.maximumDiscountAmount(), clock.instant());
        return gameplay.withCurrent(shop.mallId(), policy -> {
            requireOfferPolicy(policy, proposal.offer());
            return daily.withShopLock(shop.mallId(), shop.merchantId(), () -> {
                Campaign locked = visible(shop.mallId(), campaignId, true);
                Instant now = clock.instant();
                requireEnrollment(locked, now);
                requireSkuCanSell(shop.mallId(), shop.merchantId(), campaignId, input.skuId());
                var previous = repository.findSku(shop.mallId(), shop.merchantId(), campaignId, input.skuId());
                if (previous.isEmpty()) {
                    if (expectedVersion != null) {
                        throw conflict("报价版本已变化，请刷新");
                    }
                    repository.insert(new Enrollment(0, campaignId, shop.mallId(), shop.merchantId(),
                            shop.grant().externalShopId(), shop.shopName(), input.skuId(), sku.name(),
                            locked.draft().startAt(), locked.draft().endAt(), 1, Status.PENDING, ReviewStatus.PENDING,
                            null, proposal, null, null, null, null, locked.draft().startAt(), now, locked.draft().name()));
                    return repository.findSku(shop.mallId(), shop.merchantId(), campaignId, input.skuId())
                            .orElseThrow(ShopCampaignEnrollmentCase::missing);
                }
                var row = previous.get();
                requireVersion(row, expectedVersion);
                if (row.status() != Status.PENDING && row.status() != Status.APPROVED && row.status() != Status.REJECTED
                        && row.status() != Status.WITHDRAWN) {
                    throw conflict("该 SKU 当前不可提交");
                }
                return replace(row, row.propose(proposal, now));
            });
        });
    }

    /** 在开场前撤下待审或批准的报名，释放当前占用的排期。 */
    public Enrollment withdraw(ShopWorkspaceSession shop, long campaignId, long id, long version) {
        requireManager(shop);
        return daily.withShopLock(shop.mallId(), shop.merchantId(), () -> {
            Campaign campaign = visible(shop.mallId(), campaignId, true);
            var row = find(shop.mallId(), shop.merchantId(), campaignId, id);
            if (row.status() == Status.WITHDRAWN) {
                return row;
            }
            requireVersion(row, version);
            if (campaign.status() != CampaignStatus.PUBLISHED || !clock.instant().isBefore(row.startAt())
                    || (row.status() != Status.PENDING && row.status() != Status.APPROVED)) {
                throw conflict("只能在开场前撤回待审核或已通过的报名");
            }
            return replace(row, row.withdraw());
        });
    }

    /** 本店管理人员可下架已在售商品。 */
    public Enrollment offline(ShopWorkspaceSession shop, long campaignId, long id, long version) {
        requireManager(shop);
        return offline(shop.mallId(), shop.merchantId(), campaignId, id, version);
    }

    /** 有原大促权限的商城操作者可查看归属商城内的报价。 */
    public Page<Enrollment> listMall(MerchantIdentityVO actor, String mallId, long campaignId, String reviewType,
                                    int page, int size) {
        requireAccess(actor, mallId);
        visible(mallId, campaignId, false);
        String kind = reviewType == null ? "ALL" : reviewType.toUpperCase(java.util.Locale.ROOT);
        if (!List.of("ALL", "FIRST", "REVISION").contains(kind)) {
            throw invalid("审核筛选不合法");
        }
        return pageResult(repository.list(mallId, null, campaignId, kind, offset(page, size), size + 1), page, size);
    }

    /** 首审和复审都审核已提交的完整版本，通过时在同一店铺锁中核对排期。 */
    public Enrollment review(MerchantIdentityVO actor, String mallId, long campaignId, long id, long version,
                             boolean approved, String reason) {
        if (!requireAccess(actor, mallId).canReview()) {
            throw ShopSsoException.accessDenied();
        }
        if (!mallStatus.isEnabled(mallId)) {
            throw conflict("商城已停用");
        }
        Campaign campaign = visible(mallId, campaignId, false);
        Enrollment previous = find(mallId, null, campaignId, id);
        requireReview(previous, campaign, version);
        if (approved && dailyCore.overlaps(mallId, previous.merchantId(), spec(campaign, previous))) {
            throw scheduleConflict();
        }
        String note = approved ? null : rejection(reason);
        return gameplay.withCurrent(mallId, policy -> daily.withShopLock(mallId, previous.merchantId(), () -> {
            Campaign locked = visible(mallId, campaignId, true);
            var row = find(mallId, previous.merchantId(), campaignId, id);
            requireReview(row, locked, version);
            if (!approved) {
                return replace(row, row.reject(note));
            }
            requireSkuCanSell(mallId, row.merchantId(), campaignId, row.skuId());
            requireOfferPolicy(policy, row.pending().offer());
            if (daily.overlaps(asDaily(locked, row)) || repository.hasOtherReservation(row)) {
                throw scheduleConflict();
            }
            return replace(row, row.approve(UUID.randomUUID().toString(), clock.instant()));
        }));
    }

    /** 商城原有大促发布权限包含下架该大促的指定商品。 */
    public Enrollment mallOffline(MerchantIdentityVO actor, String mallId, long campaignId, long id, long version) {
        if (!requireAccess(actor, mallId).canPublish()) {
            throw ShopSsoException.accessDenied();
        }
        return offline(mallId, null, campaignId, id, version);
    }

    /** 已由原流程结束大促，立即关闭其中尚在售的新版商品。 */
    public void campaignEnded(String mallId, long campaignId) {
        lifecycle.campaignEnded(mallId, campaignId);
    }

    private Enrollment offline(String mallId, String merchantId, long campaignId, long id, long version) {
        var prior = find(mallId, merchantId, campaignId, id);
        var selected = daily.withShopLock(mallId, prior.merchantId(), () -> {
            visible(mallId, campaignId, true);
            Enrollment row = find(mallId, prior.merchantId(), campaignId, id);
            if (row.status() == Status.OFFLINE || row.status() == Status.ENDING) {
                return row;
            }
            requireVersion(row, version);
            if (row.status() != Status.ACTIVE || !clock.instant().isBefore(row.endAt())) {
                throw conflict("只有本场在售商品可以下架");
            }
            return replace(row, row.move(Status.ENDING, "商品下架待确认", row.activityId(), clock.instant()));
        });
        if (selected.status() == Status.ENDING) {
            lifecycle.stopNow(selected);
        }
        return find(mallId, prior.merchantId(), campaignId, id);
    }

    private Access requireAccess(MerchantIdentityVO actor, String mallId) {
        return campaigns.access(actor.accountId()).stream().filter(item -> mallId.equals(item.mallId())).findFirst()
                .orElseThrow(ShopSsoException::accessDenied);
    }

    private void requireSkuCanSell(String mallId, String merchantId, long campaignId, String skuId) {
        if (enforcement.isCampaignSkuTakenDown(mallId, merchantId, campaignId, skuId)) {
            throw conflict("该商品已被平台下架，本场大促不可恢复");
        }
    }

    private static void requireOfferPolicy(MallGameplay policy, EnrollmentInput offer) {
        if (!policy.allows(offer.playType())) {
            throw invalid("当前商城未开放此拼团玩法");
        }
        if (offer.tiers().stream().anyMatch(tier -> !policy.allowsDiscount(tier.strategy()))) {
            throw invalid("商城未开放所选优惠方式");
        }
    }

    private static ShopSkuPort.Sku sku(ShopSkuPort.Verification verification, String skuId) {
        var sku = verification.items().stream().filter(item -> skuId.equals(item.skuId())).findFirst()
                .orElseThrow(ShopSkuPort::unavailable);
        if ("RETRY".equals(sku.status())) {
            throw ShopSkuPort.unavailable();
        }
        if (!"SELLABLE".equals(sku.status())) {
            throw invalid("商品已下架、不存在或不属于本店");
        }
        return sku;
    }

    private static String rejection(String reason) {
        try {
            return CampaignRules.text(reason, 500, true, "驳回原因");
        } catch (MerchantException failure) {
            throw invalid(failure.getMessage());
        }
    }

    private static ShopDailyActivity asDaily(Campaign campaign, Enrollment row) {
        return new ShopDailyActivity("campaign-" + row.id(), row.mallId(), row.merchantId(), row.externalShopId(),
                row.version(), ShopDailyActivity.Status.SCHEDULED, spec(campaign, row), row.goodsName(),
                row.pending().originalPrice(), row.publicationId(), null, null, row.startAt());
    }

    private static ShopDailyActivity.Spec spec(Campaign campaign, Enrollment row) {
        var offer = row.pending().offer();
        return new ShopDailyActivity.Spec(row.skuId(), campaign.draft().name(), offer.playType(), row.startAt(),
                row.endAt(), offer.validMinutes(), 1, offer.tiers().stream().map(tier ->
                        new ShopDailyActivity.Tier(tier.targetCount(), tier.memberPrice(), tier.leaderPrice())).toList(),
                offer.skipGroupPrice());
    }

    private Campaign visible(String mallId, long campaignId, boolean lock) {
        Campaign campaign = campaigns.find(mallId, campaignId, lock);
        if (campaign == null || campaign.status() == CampaignStatus.DRAFT) {
            throw missing();
        }
        return campaign;
    }

    private Enrollment find(String mallId, String merchantId, long campaignId, long id) {
        return repository.find(mallId, merchantId, campaignId, id).orElseThrow(ShopCampaignEnrollmentCase::missing);
    }

    private Enrollment replace(Enrollment previous, Enrollment revised) {
        if (!repository.replace(previous, revised)) {
            throw conflict("报名已变化，请刷新");
        }
        return revised;
    }

    private void requireReview(Enrollment row, Campaign campaign, long version) {
        requireVersion(row, version);
        if (campaign.status() != CampaignStatus.PUBLISHED || !clock.instant().isBefore(row.startAt())
                || row.reviewStatus() != ReviewStatus.PENDING || row.pending() == null) {
            throw conflict("大促已开场或该报价已处理");
        }
    }

    private static void requireVersion(Enrollment row, Long expected) {
        if (expected == null || row.version() != expected) {
            throw conflict("报价版本已变化，请刷新");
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

    private static ShopSsoException scheduleConflict() {
        return conflict("该 SKU 已有其他拼团占用相同时段");
    }

    private static ShopSsoException missing() {
        return new ShopSsoException(404, "SHOP_CAMPAIGN_NOT_FOUND", "大促或对应报名不存在");
    }

    private static int offset(int page, int size) {
        if (page < 1 || page > 100000 || size < 1 || size > 100) {
            throw invalid("分页参数不合法");
        }
        return (page - 1) * size;
    }

    private static <T> Page<T> pageResult(List<T> items, int page, int size) {
        return new Page<>(items.stream().limit(size).toList(), page, size, items.size() > size);
    }
}
