package groupbuy.ops.cases.activity.campaign;

import groupbuy.ops.domain.activity.campaign.adapter.repository.ICampaignRepository;
import groupbuy.ops.domain.activity.campaign.adapter.port.ShopCampaignCorePort;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ShopCampaignEnrollmentRepository;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.*;
import static groupbuy.ops.domain.activity.campaign.service.ShopCampaignEnrollmentRules.disqualifiedAtOpening;

/** 调度大促 SKU 的开场复核、幂等发布和提前下架。 */
@Slf4j
@Service
@MerchantFeatureComponent
public class ShopCampaignEnrollmentLifecycle {
    private static final int CLAIM_LIMIT = 30;
    private static final int CLAIM_SECONDS = 180;
    private static final int RETRY_SECONDS = 15;
    private static final String SKU_UNAVAILABLE = "商城商品资料暂不可用，等待复核";
    private final ICampaignRepository campaigns;
    private final ShopCampaignEnrollmentRepository repository;
    private final ShopSkuPort catalog;
    private final ShopCampaignCorePort core;
    private final Clock clock;

    @Autowired
    public ShopCampaignEnrollmentLifecycle(ICampaignRepository campaigns, ShopCampaignEnrollmentRepository repository,
                                           ShopSkuPort catalog, ShopCampaignCorePort core) {
        this(campaigns, repository, catalog, core, Clock.systemUTC());
    }

    ShopCampaignEnrollmentLifecycle(ICampaignRepository campaigns, ShopCampaignEnrollmentRepository repository,
                                    ShopSkuPort catalog, ShopCampaignCorePort core, Clock clock) {
        this.campaigns = campaigns;
        this.repository = repository;
        this.catalog = catalog;
        this.core = core;
        this.clock = clock;
    }

    /** 每批先去重商品再按店铺复核，单个商品故障只影响自己的报名。 */
    public void advance() {
        var claims = repository.due(clock.instant(), CLAIM_LIMIT).stream().map(this::prepare)
                .filter(Objects::nonNull).collect(Collectors.groupingBy(
                        row -> new ShopKey(row.mallId(), row.merchantId(), row.externalShopId())));
        claims.forEach(this::verify);
    }

    /** 已决定停止售卖，立即尝试核心关闭，失败后保留待重试状态。 */
    public boolean stopNow(Enrollment row) {
        if (row.status() != Status.ENDING) {
            return row.status() == Status.OFFLINE;
        }
        Instant now = clock.instant();
        if (row.nextAttemptAt() != null && row.nextAttemptAt().isAfter(now)) {
            return false;
        }
        var claimed = row.move(Status.ENDING, row.reason(), row.activityId(), now.plusSeconds(CLAIM_SECONDS));
        if (!repository.replace(row, claimed)) {
            return false;
        }
        return close(claimed);
    }

    /** 原大促已结束时，新版已售商品也进入现有下架与重试语义。 */
    public void campaignEnded(String mallId, long campaignId) {
        Campaign campaign = campaigns.find(mallId, campaignId, false);
        if (campaign == null || campaign.status() != CampaignStatus.ENDED) {
            return;
        }
        int offset = 0;
        boolean uncertain = false;
        while (true) {
            var rows = repository.list(mallId, null, campaignId, null, offset, 100);
            for (var row : rows) {
                if ((row.status() == Status.ACTIVE || row.status() == Status.ENDING
                        || row.status() == Status.WAITING_VERIFICATION) && !stopForCampaign(row, clock.instant())) {
                    uncertain = true;
                }
            }
            if (rows.size() < 100) {
                break;
            }
            offset += rows.size();
        }
        if (uncertain) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN, "部分大促商品下架待确认，请稍后刷新");
        }
    }

    private Enrollment prepare(Enrollment row) {
        Instant now = clock.instant();
        try {
            Campaign campaign = campaigns.find(row.mallId(), row.campaignId(), false);
            boolean saleEnded = campaign == null || campaign.status() != CampaignStatus.PUBLISHED;
            if (row.status() == Status.ENDING) {
                stopNow(row);
                return null;
            }
            if (row.status() == Status.PENDING) {
                repository.replace(row, row.timeout());
                return null;
            }
            if (row.status() == Status.ACTIVE) {
                if (!now.isBefore(row.endAt())) {
                    repository.replace(row, row.move(Status.ENDED, null, row.activityId(), null));
                } else if (saleEnded) {
                    stopForCampaign(row, now);
                }
                return null;
            }
            if (saleEnded && now.isBefore(row.startAt()) && row.status() == Status.APPROVED) {
                var terminal = clearUnreviewed(row);
                repository.replace(row, terminal.move(Status.NOT_EFFECTIVE, "大促已结束", null, null));
                return null;
            }

            var claimed = clearUnreviewed(row);
            claimed = claimed.move(Status.WAITING_VERIFICATION, row.reason(), row.activityId(), now.plusSeconds(CLAIM_SECONDS));
            if (!repository.replace(row, claimed)) {
                return null;
            }
            return preparePublish(claimed, saleEnded, now);
        } catch (RuntimeException failure) {
            log.warn("大促商品处理失败 mallId={} campaignId={} enrollmentId={} errorType={}", row.mallId(),
                    row.campaignId(), row.id(), failure.getClass().getSimpleName());
            return null;
        }
    }

    private Enrollment preparePublish(Enrollment claimed, boolean saleEnded, Instant now) {
        try {
            var existing = core.find(claimed);
            if (existing.isPresent()) {
                if (saleEnded && now.isBefore(claimed.endAt())) {
                    core.stop(claimed);
                    repository.replace(claimed, claimed.move(Status.OFFLINE, "大促已结束", existing.get(), null));
                } else {
                    Status status = now.isBefore(claimed.endAt()) ? Status.ACTIVE : Status.ENDED;
                    repository.replace(claimed, claimed.move(status, null, existing.get(),
                            status == Status.ACTIVE ? claimed.endAt() : null));
                }
                return null;
            }
            if (saleEnded || !now.isBefore(claimed.endAt())) {
                neverOpen(claimed, saleEnded ? "大促已结束" : "大促结束时商品仍未通过复核");
                return null;
            }
            return claimed;
        } catch (RuntimeException failure) {
            retry(claimed, failure instanceof ShopSsoException
                    ? failure.getMessage() : SKU_UNAVAILABLE);
            return null;
        }
    }

    private void verify(ShopKey shop, List<Enrollment> rows) {
        List<String> skuIds = rows.stream().map(Enrollment::skuId).distinct().toList();
        final ShopSkuPort.Verification verification;
        final Map<String, ShopSkuPort.Sku> items;
        try {
            verification = catalog.verify(shop.mallId(), shop.externalShopId(), skuIds);
            items = verification.items().stream().collect(Collectors.toMap(ShopSkuPort.Sku::skuId, sku -> sku));
        } catch (RuntimeException failure) {
            rows.forEach(row -> retry(row, SKU_UNAVAILABLE));
            return;
        }
        for (var row : rows) {
            try {
                verifyAndOpen(row, verification, items.get(row.skuId()));
            } catch (ShopSsoException failure) {
                if (failure.status() >= 500) {
                    retry(row, failure.getMessage());
                } else {
                    try {
                        neverOpen(row, failure.getMessage());
                    } catch (RuntimeException shutdown) {
                        retry(row, SKU_UNAVAILABLE);
                    }
                }
            } catch (RuntimeException failure) {
                retry(row, SKU_UNAVAILABLE);
                log.warn("大促开场确认失败 mallId={} campaignId={} enrollmentId={} errorType={}",
                        row.mallId(), row.campaignId(), row.id(), failure.getClass().getSimpleName());
            }
        }
    }

    private void verifyAndOpen(Enrollment row, ShopSkuPort.Verification verification, ShopSkuPort.Sku sku) {
        // 以原定开场核对资格。因商城请求超时重试不延长大促本身的结束时间。
        if (disqualifiedAtOpening(row.startAt(), verification.shopEligibility(), verification.shopEligibilityChangedAt())) {
            neverOpen(row, "店铺拼团资格已暂停或在原定开场后才恢复");
            return;
        }
        if (sku == null || "RETRY".equals(sku.status())) {
            retry(row, SKU_UNAVAILABLE);
            return;
        }
        if (!"SELLABLE".equals(sku.status())) {
            String reason = switch (sku.status()) {
                case "OFF_SHELF" -> "商城商品已下架";
                case "NOT_FOUND" -> "商城商品已不存在";
                default -> "商城商品不属于本店";
            };
            neverOpen(row, reason);
            return;
        }

        Campaign current = campaigns.find(row.mallId(), row.campaignId(), false);
        if (current == null || current.status() != CampaignStatus.PUBLISHED || !clock.instant().isBefore(row.endAt())) {
            neverOpen(row, "大促已结束");
            return;
        }
        String activityId = core.activate(current, row);
        // 若商城在开场调用发出后提前结束，立即补关，防止晚到发布覆盖结束决定。
        Campaign latest = campaigns.find(row.mallId(), row.campaignId(), false);
        if (latest == null || latest.status() != CampaignStatus.PUBLISHED) {
            var ending = row.move(Status.ENDING, "大促已结束，正在确认商品下架", activityId, clock.instant());
            if (repository.replace(row, ending)) {
                stopNow(ending);
            } else {
                core.stop(row);
            }
            return;
        }
        if (!repository.replace(row, row.move(Status.ACTIVE, null, activityId, row.endAt()))) {
            // 由成功取得同一幂等意图的调度者对账；已有下架决定时补关。
            repository.find(row.mallId(), row.merchantId(), row.campaignId(), row.id())
                    .filter(existing -> existing.status() == Status.ENDING || existing.status() == Status.OFFLINE)
                    .ifPresent(core::stop);
        }
    }

    private boolean stopForCampaign(Enrollment row, Instant now) {
        if (row.status() == Status.ENDING) {
            return stopNow(row);
        }
        if (row.status() == Status.ACTIVE && !now.isBefore(row.endAt())) {
            repository.replace(row, row.move(Status.ENDED, null, row.activityId(), null));
            return true;
        }
        var ending = row.move(Status.ENDING, "大促已结束，正在确认商品下架", row.activityId(), now);
        return repository.replace(row, ending) && stopNow(ending);
    }

    private boolean close(Enrollment claimed) {
        try {
            core.stop(claimed);
            return repository.replace(claimed, claimed.move(Status.OFFLINE, "商品已下架", claimed.activityId(), null));
        } catch (RuntimeException failure) {
            retry(claimed, "商品下架待确认");
            return false;
        }
    }

    private void neverOpen(Enrollment row, String reason) {
        core.stop(row);
        repository.replace(row, row.move(Status.NOT_EFFECTIVE, reason, null, null));
    }

    private void retry(Enrollment row, String reason) {
        try {
            repository.replace(row, row.move(row.status(), reason, row.activityId(), clock.instant().plusSeconds(RETRY_SECONDS)));
        } catch (RuntimeException failure) {
            // 领取租约失效后允许下一次扫描恢复未确认的结果。
            log.warn("大促重试时间写回失败 mallId={} campaignId={} enrollmentId={} errorType={}",
                    row.mallId(), row.campaignId(), row.id(), failure.getClass().getSimpleName());
        }
    }

    private static Enrollment clearUnreviewed(Enrollment row) {
        return row.reviewStatus() == ReviewStatus.PENDING ? row.timeout() : row;
    }

    private record ShopKey(String mallId, String merchantId, String externalShopId) {}
}
