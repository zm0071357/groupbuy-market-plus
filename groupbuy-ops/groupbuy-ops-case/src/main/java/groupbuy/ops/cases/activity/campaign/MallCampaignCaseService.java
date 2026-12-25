package groupbuy.ops.cases.activity.campaign;

import groupbuy.ops.cases.shop.onboarding.IShopMembershipCaseService;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import groupbuy.ops.domain.activity.campaign.service.CampaignRules;
import groupbuy.ops.domain.activity.campaign.adapter.port.CampaignSkuEnforcementPort;
import groupbuy.ops.domain.mall.catalog.adapter.port.AudienceTagValidationPort;
import groupbuy.ops.domain.activity.campaign.adapter.port.ICampaignCorePort;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ICampaignRepository;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopMallStatusPort;
import groupbuy.ops.domain.shop.onboarding.model.valobj.AuthorizedShopVO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** 从商家身份和有效商铺授权确定大促的操作边界。 */
@MerchantFeatureComponent
@Service
public class MallCampaignCaseService {
    private final ICampaignRepository repository;
    private final ICampaignCorePort core;
    private final IShopMembershipCaseService shops;
    private final IShopMallStatusPort mallStatus;
    private final TransactionTemplate transaction;
    private final MallGameplayRepository gameplay;
    private final CampaignSkuEnforcementPort enforcement;
    private final ShopSkuPort catalog;
    private final AudienceTagValidationPort audienceTags;

    public MallCampaignCaseService(ICampaignRepository repository, ICampaignCorePort core,
                                   IShopMembershipCaseService shops, IShopMallStatusPort mallStatus,
                                   PlatformTransactionManager transactionManager, MallGameplayRepository gameplay,
                                   ShopSkuPort catalog, CampaignSkuEnforcementPort enforcement,
                                   AudienceTagValidationPort audienceTags) {
        this.repository = repository;
        this.core = core;
        this.shops = shops;
        this.mallStatus = mallStatus;
        this.transaction = new TransactionTemplate(transactionManager);
        this.gameplay = gameplay;
        this.enforcement = enforcement;
        this.catalog = catalog;
        this.audienceTags = audienceTags;
    }

    public List<Access> access(MerchantIdentityVO actor) {
        return repository.access(actor.accountId());
    }

    public List<Grant> grants(MerchantIdentityVO actor, String mallId, long after, int limit) {
        if (!mallAccess(actor, mallId).canManageGrants()) {
            throw error(MerchantErrorCodeEnum.FORBIDDEN);
        }
        page(after, limit);
        return repository.grants(mallId, after, limit);
    }

    public void saveGrant(MerchantIdentityVO actor, String mallId, Grant grant) {
        if (!mallAccess(actor, mallId).canManageGrants()) {
            throw error(MerchantErrorCodeEnum.FORBIDDEN);
        }
        if (grant.accountId() <= 0 || !repository.accountExists(grant.accountId())) {
            throw new MerchantException(MerchantErrorCodeEnum.NOT_FOUND, "商家账号不存在");
        }
        repository.saveGrant(mallId, grant);
    }

    public List<Campaign> listForMall(MerchantIdentityVO actor, String mallId, long after, int limit) {
        mallAccess(actor, mallId);
        page(after, limit);
        return repository.campaigns(mallId, after, limit, false);
    }

    public Campaign detailForMall(MerchantIdentityVO actor, String mallId, long campaignId) {
        mallAccess(actor, mallId);
        return campaign(mallId, campaignId, false);
    }

    /** 读取有发布权限的商城当前可用于大促的玩法和优惠。 */
    public MallGameplay options(MerchantIdentityVO actor, String mallId) {
        publishAccess(actor, mallId);
        return gameplay.effective(mallId);
    }

    public Campaign create(MerchantIdentityVO actor, String mallId, Draft input) {
        publishAccess(actor, mallId);
        requireEnabledMall(mallId);
        Draft draft = CampaignRules.draft(input);
        return gameplay.withCurrent(mallId, policy -> {
            requireCampaignPolicy(policy, draft.rules());
            validateAudienceTags(mallId, draft.rules(), false);
            long id = repository.insertCampaign(mallId, draft);
            return new Campaign(id, mallId, draft, CampaignStatus.DRAFT);
        });
    }

    public Campaign edit(MerchantIdentityVO actor, String mallId, long id, Draft input) {
        return edit(actor, mallId, id, input, true);
    }

    /** 大促草稿显式提交空标签列表才能清除既有的多标签配置。 */
    public Campaign edit(MerchantIdentityVO actor, String mallId, long id, Draft input, boolean audienceProvided) {
        publishAccess(actor, mallId);
        requireEnabledMall(mallId);
        return gameplay.withCurrent(mallId, policy -> {
            Campaign current = campaign(mallId, id, true);
            if (current.status() == CampaignStatus.DRAFT && !audienceProvided
                    && current.draft().rules().requiredAudienceTagIds().size() > 1) {
                throw conflict("请明确提交活动人群标签，清除标签时请传入空列表");
            }
            Campaign next = switch (current.status()) {
                case DRAFT -> new Campaign(id, mallId, CampaignRules.draft(input), current.status());
                case PUBLISHED -> new Campaign(id, mallId, displayOnly(current.draft(), input), current.status());
                case ENDED -> throw conflict("活动已结束");
            };
            if (current.status() == CampaignStatus.DRAFT) {
                requireCampaignPolicy(policy, next.draft().rules());
                validateAudienceTags(mallId, next.draft().rules(), false);
            }
            repository.updateCampaign(next);
            return next;
        });
    }

    public Campaign publish(MerchantIdentityVO actor, String mallId, long id) {
        publishAccess(actor, mallId);
        requireEnabledMall(mallId);
        return gameplay.withCurrent(mallId, policy -> {
            repository.lockMall(mallId);
            Campaign current = campaign(mallId, id, true);
            if (current.status() == CampaignStatus.PUBLISHED) {
                return current;
            }
            if (current.status() != CampaignStatus.DRAFT || !Instant.now().isBefore(current.draft().enrollEnd())) {
                throw conflict("报名已截止，无法发布活动");
            }
            requireCampaignPolicy(policy, current.draft().rules());
            validateAudienceTags(mallId, current.draft().rules(), true);
            if (repository.overlaps(current)) {
                throw conflict("同一商城的大促正式活动时间不能重叠");
            }
            Campaign next = new Campaign(id, mallId, current.draft(), CampaignStatus.PUBLISHED);
            repository.updateCampaign(next);
            return next;
        });
    }

    public Campaign end(MerchantIdentityVO actor, String mallId, long id) {
        publishAccess(actor, mallId);
        Campaign ended = markEnded(mallId, id);
        boolean uncertain = false;
        long after = 0;
        while (true) {
            List<Submission> rows = repository.submissions(mallId, id, null, after, 100);
            for (Submission row : rows) {
                if (row.needsOffline() && !tryOffline(row)) {
                    uncertain = true;
                }
            }
            if (rows.size() < 100) {
                break;
            }
            after = rows.get(rows.size() - 1).id();
        }
        if (uncertain) {
            throw uncertainOffline();
        }
        return ended;
    }

    public List<Submission> mallSubmissions(MerchantIdentityVO actor, String mallId, long id, long after, int limit) {
        mallAccess(actor, mallId);
        page(after, limit);
        campaign(mallId, id, false);
        return repository.submissions(mallId, id, null, after, limit);
    }

    public Submission review(MerchantIdentityVO actor, String mallId, long id, long submissionId,
                             boolean approved, String reason) {
        if (!mallAccess(actor, mallId).canReview()) {
            throw error(MerchantErrorCodeEnum.FORBIDDEN);
        }
        requireEnabledMall(mallId);
        Submission candidate = approved ? submission(mallId, id, submissionId, false) : null;
        boolean checkedStoreRules = approved && requireStoreGameplay(mallId, candidate.merchantId(), candidate.offer());
        return gameplay.withCurrent(mallId, policy -> {
            Campaign activity = campaign(mallId, id, true);
            if (activity.status() != CampaignStatus.PUBLISHED || !Instant.now().isBefore(activity.draft().startAt())) {
                throw conflict("活动已开始或结束，无法审核");
            }
            Submission row = submission(mallId, id, submissionId, true);
            if (row.status() != SubmissionStatus.PENDING) {
                throw conflict("该报名当前不可审核");
            }
            if (approved) {
                if (checkedStoreRules && (!Objects.equals(candidate.merchantId(), row.merchantId())
                        || !Objects.equals(candidate.offer(), row.offer()))) {
                    throw conflict("报价已变化，请刷新后重新审核");
                }
                requireSkuCanSell(mallId, row.merchantId(), id, row.offer().goodsId());
                requireOfferPolicy(policy, row.offer());
            }
            String note = approved ? null : CampaignRules.text(reason, 500, true, "驳回原因");
            update(row, approved ? SubmissionStatus.APPROVED : SubmissionStatus.REJECTED, note, null, false, null);
            return submission(mallId, id, submissionId, false);
        });
    }

    public List<Campaign> listForShop(MerchantIdentityVO actor, long shopId, long after, int limit) {
        AuthorizedShopVO shop = shops.requireActiveShop(actor, shopId);
        page(after, limit);
        return repository.campaigns(shop.mallId(), after, limit, true);
    }

    public List<Product> products(MerchantIdentityVO actor, long shopId, long after, int limit) {
        AuthorizedShopVO shop = shops.requireActiveShop(actor, shopId);
        page(after, limit);
        return core.products(shop.mallId(), shop.externalShopId(), after, limit);
    }

    public List<Submission> shopSubmissions(MerchantIdentityVO actor, long shopId, long id, long after, int limit) {
        AuthorizedShopVO shop = shops.requireActiveShop(actor, shopId);
        page(after, limit);
        requireVisible(campaign(shop.mallId(), id, false));
        return repository.submissions(shop.mallId(), id, shopId, after, limit);
    }

    public Submission submit(MerchantIdentityVO actor, long shopId, long id, Offer input) {
        AuthorizedShopVO shop = shops.requireActiveShop(actor, shopId);
        Campaign initial = campaign(shop.mallId(), id, false);
        requireEnrollment(initial);
        Offer offer = CampaignRules.offer(input, initial.draft().rules());
        requireStoreGameplay(shop.mallId(), shop.externalShopId(), offer);
        core.preview(initial, shop.externalShopId(), offer);
        return gameplay.withCurrent(shop.mallId(), policy -> {
            requireOfferPolicy(policy, offer);
            Campaign activity = campaign(shop.mallId(), id, true);
            requireEnrollment(activity);
            requireSkuCanSell(shop.mallId(), shop.externalShopId(), id, offer.goodsId());
            Submission existing = repository.findProduct(shop.mallId(), id, shopId, offer.goodsId());
            long submissionId;
            if (existing == null) {
                submissionId = repository.insertSubmission(activity, shopId, shop.externalShopId(), actor.accountId(), offer);
            } else {
                if (existing.status() != SubmissionStatus.PENDING && existing.status() != SubmissionStatus.REJECTED) {
                    throw conflict("已通过或已退出的商品不可重新提交");
                }
                repository.revise(existing, offer);
                submissionId = existing.id();
            }
            return submission(shop.mallId(), id, submissionId, false);
        });
    }

    public Submission withdraw(MerchantIdentityVO actor, long shopId, long id, long submissionId) {
        AuthorizedShopVO shop = shops.requireActiveShop(actor, shopId);
        return transaction.execute(ignored -> {
            Campaign activity = campaign(shop.mallId(), id, true);
            if (activity.status() != CampaignStatus.PUBLISHED || !Instant.now().isBefore(activity.draft().startAt())) {
                throw conflict("活动已开场或结束，无法撤回");
            }
            Submission row = ownedSubmission(shop, id, submissionId, true);
            if (row.status() == SubmissionStatus.WITHDRAWN) {
                return row;
            }
            if (row.status() != SubmissionStatus.APPROVED) {
                throw conflict("只有审核通过的报名可撤回");
            }
            update(row, SubmissionStatus.WITHDRAWN, null, null, false, null);
            return ownedSubmission(shop, id, submissionId, false);
        });
    }

    public Submission shopOffline(MerchantIdentityVO actor, long shopId, long id, long submissionId) {
        AuthorizedShopVO shop = shops.requireActiveShop(actor, shopId);
        return offline(shop.mallId(), shopId, id, submissionId);
    }

    public Submission forceOffline(MerchantIdentityVO actor, String mallId, long id, long submissionId) {
        publishAccess(actor, mallId);
        return offline(mallId, null, id, submissionId);
    }

    /** 先关闭本地发布入口，通过核心终止成功后才确认下架。 */
    private Submission offline(String mallId, Long shopId, long id, long submissionId) {
        Submission selected = transaction.execute(ignored -> {
            Campaign activity = campaign(mallId, id, true);
            Submission row = submission(mallId, id, submissionId, true);
            if (shopId != null && row.shopId() != shopId) {
                throw error(MerchantErrorCodeEnum.NOT_FOUND);
            }
            if (row.status() == SubmissionStatus.OFFLINE) {
                return row;
            }
            if (activity.status() != CampaignStatus.PUBLISHED || Instant.now().isBefore(activity.draft().startAt())
                    || (row.status() != SubmissionStatus.ACTIVE && row.status() != SubmissionStatus.APPROVED)) {
                throw conflict("该报名当前不可下架");
            }
            update(row, SubmissionStatus.OFFLINE, "商品已下架", row.activityId(), true, Instant.now());
            return submission(mallId, id, submissionId, false);
        });
        if (selected.needsOffline() && !tryOffline(selected)) {
            throw uncertainOffline();
        }
        return submission(mallId, id, submissionId, false);
    }

    /** 调度失败的任务保留状态，核心通过同一报名编号执行幂等发布和下架。 */
    public void advance() {
        Instant now = Instant.now();
        repository.expireAudits(now);
        for (Campaign ending : repository.dueEnding(now, 20)) {
            markEnded(ending.mallId(), ending.id());
        }
        for (Submission pending : repository.dueOffline(now, 30)) {
            tryOffline(pending);
        }
        for (Submission row : repository.duePublishing(now, 30)) {
            Campaign activity = campaign(row.mallId(), row.campaignId(), false);
            if (activity.status() != CampaignStatus.PUBLISHED || !Instant.now().isBefore(activity.draft().endAt())) {
                continue;
            }
            var outcome = core.publish(activity, row);
            if (outcome.activityId() != null) {
                repository.transition(row, SubmissionStatus.ACTIVE, null, outcome.activityId(), false, null);
            } else if (outcome.retryable()) {
                repository.transition(row, SubmissionStatus.APPROVED, outcome.rejectedReason(), null, false,
                        Instant.now().plusSeconds(15));
            } else {
                repository.transition(row, SubmissionStatus.NOT_EFFECTIVE, outcome.rejectedReason(), null, false, null);
            }
        }
    }

    private Campaign markEnded(String mallId, long id) {
        return transaction.execute(ignored -> {
            Campaign existing = campaign(mallId, id, true);
            if (existing.status() == CampaignStatus.ENDED) {
                return existing;
            }
            if (existing.status() != CampaignStatus.PUBLISHED) {
                throw conflict("只有已发布的大促可以结束");
            }
            Campaign ended = new Campaign(id, mallId, existing.draft(), CampaignStatus.ENDED);
            repository.updateCampaign(ended);
            repository.closeCampaignSubmissions(ended, Instant.now());
            return ended;
        });
    }

    private boolean tryOffline(Submission row) {
        try {
            core.offline(row.id());
            repository.transition(row, SubmissionStatus.OFFLINE, row.reason(), row.activityId(), false, null);
            return true;
        } catch (MerchantException unavailable) {
            repository.transition(row, SubmissionStatus.OFFLINE, row.reason(), row.activityId(), true,
                    Instant.now().plusSeconds(15));
            return false;
        }
    }

    private static Draft displayOnly(Draft saved, Draft requested) {
        if (requested == null) {
            throw error(MerchantErrorCodeEnum.INVALID_PARAMETER);
        }
        if ((requested.enrollStart() != null && !Objects.equals(saved.enrollStart(), requested.enrollStart()))
                || (requested.enrollEnd() != null && !Objects.equals(saved.enrollEnd(), requested.enrollEnd()))
                || (requested.startAt() != null && !Objects.equals(saved.startAt(), requested.startAt()))
                || (requested.endAt() != null && !Objects.equals(saved.endAt(), requested.endAt()))
                || (requested.rules() != null && !Objects.equals(saved.rules(), requested.rules()))) {
            throw conflict("发布后只能修改活动展示内容");
        }
        return new Draft(CampaignRules.text(requested.name(), 100, true, "活动名称"),
                CampaignRules.text(requested.description(), 1000, false, "活动说明"), saved.enrollStart(),
                saved.enrollEnd(), saved.startAt(), saved.endAt(), saved.rules());
    }

    private Campaign campaign(String mallId, long id, boolean lock) {
        Campaign activity = repository.find(mallId, id, lock);
        if (activity == null) {
            throw error(MerchantErrorCodeEnum.NOT_FOUND);
        }
        return activity;
    }

    private Submission submission(String mallId, long id, long submissionId, boolean lock) {
        Submission row = repository.findSubmission(mallId, id, submissionId, lock);
        if (row == null) {
            throw error(MerchantErrorCodeEnum.NOT_FOUND);
        }
        return row;
    }

    private Submission ownedSubmission(AuthorizedShopVO shop, long id, long submissionId, boolean lock) {
        Submission row = submission(shop.mallId(), id, submissionId, lock);
        if (row.shopId() != shop.shopAccountId()) {
            throw error(MerchantErrorCodeEnum.NOT_FOUND);
        }
        return row;
    }

    private Access mallAccess(MerchantIdentityVO actor, String mallId) {
        return access(actor).stream().filter(entry -> entry.mallId().equals(mallId)).findFirst()
                .orElseThrow(() -> error(MerchantErrorCodeEnum.FORBIDDEN));
    }

    private void publishAccess(MerchantIdentityVO actor, String mallId) {
        if (!mallAccess(actor, mallId).canPublish()) {
            throw error(MerchantErrorCodeEnum.FORBIDDEN);
        }
    }

    private void requireEnabledMall(String mallId) {
        if (!mallStatus.isEnabled(mallId)) {
            throw conflict("商城已停用");
        }
    }

    private static void requireVisible(Campaign campaign) {
        if (campaign.status() == CampaignStatus.DRAFT) {
            throw error(MerchantErrorCodeEnum.NOT_FOUND);
        }
    }

    private static void requireEnrollment(Campaign campaign) {
        Instant now = Instant.now();
        Draft draft = campaign.draft();
        if (campaign.status() != CampaignStatus.PUBLISHED || now.isBefore(draft.enrollStart())
                || !now.isBefore(draft.enrollEnd())) {
            throw conflict("当前不在报名期");
        }
    }

    private static void page(long after, int limit) {
        if (after < 0 || limit < 1 || limit > 100) {
            throw error(MerchantErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    private void update(Submission row, SubmissionStatus status, String reason, Long activityId,
                        boolean needsOffline, Instant retryAfter) {
        if (!repository.transition(row, status, reason, activityId, needsOffline, retryAfter)) {
            throw conflict("报名状态已变化，请刷新");
        }
    }

    private boolean requireStoreGameplay(String mallId, String merchantId, Offer offer) {
        try {
            var verification = catalog.verifyIfConfigured(mallId, merchantId, List.of(offer.goodsId()));
            if (verification.isEmpty()) {
                return false;
            }
            var allowed = verification.get().allowedPlayTypes();
            String playType = offer.play() == Play.TIERED ? "LADDER" : offer.play().name();
            if (allowed != null && !allowed.contains(playType)) {
                throw conflict("商城未向该店铺开放此拼团玩法");
            }
            return true;
        } catch (ShopSsoException failure) {
            if (failure.status() >= 500) {
                throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "商城商品服务暂不可用，请稍后重试");
            }
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "商品编号无法使用商城商品服务复核");
        }
    }

    private void requireSkuCanSell(String mallId, String merchantId, long campaignId, String skuId) {
        if (enforcement.isCampaignSkuTakenDown(mallId, merchantId, campaignId, skuId)) {
            throw conflict("该商品已被平台下架，本场大促不可恢复");
        }
    }

    private void validateAudienceTags(String mallId, Rules rules, boolean publishing) {
        audienceTags.validate(mallId, rules.requiredAudienceTagIds(), false, publishing);
    }

    private static void requireCampaignPolicy(MallGameplay policy, Rules rules) {
        requirePolicy(policy, rules.plays(), rules.strategies());
    }

    private static void requireOfferPolicy(MallGameplay policy, Offer offer) {
        requirePolicy(policy, List.of(offer.play()), offer.tiers().stream().map(Tier::strategy).toList());
    }

    private static void requirePolicy(MallGameplay policy, List<Play> plays, List<Strategy> strategies) {
        if (plays.stream().anyMatch(play -> !policy.allows(play.name()))) {
            throw conflict("当前商城未开放所选拼团玩法");
        }
        if (strategies.stream().anyMatch(strategy -> !policy.allowsDiscount(strategy.name()))) {
            throw conflict("商城未开放所选优惠方式");
        }
    }

    private static MerchantException conflict(String message) {
        return new MerchantException(MerchantErrorCodeEnum.CONFLICT, message);
    }

    private static MerchantException uncertainOffline() {
        return new MerchantException(MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN, "下架结果暂未确认，请稍后刷新或重试");
    }

    private static MerchantException error(MerchantErrorCodeEnum code) {
        return new MerchantException(code);
    }
}
