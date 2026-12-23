package groupbuy.market.plus.infrastructure.adapter.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import groupbuy.market.plus.domain.activity.adapter.repository.ActivityAdminRepository;
import groupbuy.market.plus.domain.activity.adapter.repository.ShopDailyActivityRepository;
import groupbuy.market.plus.domain.activity.model.entity.ManagedActivityEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityAudienceRuleVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyPrice;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO;
import groupbuy.market.plus.domain.activity.service.admin.CampaignProductPricing;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.infrastructure.dao.ActivityAdminDao;
import groupbuy.market.plus.infrastructure.dao.ActivityDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao;
import groupbuy.market.plus.infrastructure.dao.ShopDailyPublicationDao;
import groupbuy.market.plus.infrastructure.dao.po.Activity;
import groupbuy.market.plus.infrastructure.dao.po.CampaignProduct;
import groupbuy.market.plus.infrastructure.dao.po.ManagedActivity;
import groupbuy.market.plus.infrastructure.dao.po.SCSkuActivity;
import groupbuy.market.plus.infrastructure.dao.po.Sku;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** 运营管理持久化，活动与路由在同一个事务中生效，店铺日常活动和平台大促分别记录发布。 */
@Repository
public class ActivityAdminRepositoryImpl implements ActivityAdminRepository, ShopDailyActivityRepository {

    private static final int ORDINARY_GAMEPLAY_MASK = 1;

    @Resource
    private ActivityAdminDao adminDao;
    @Resource
    private ActivityDao activityDao;
    @Resource
    private ShopDailyPublicationDao shopDailyDao;
    @Resource
    private GroupBuyTeamDao groupBuyTeamDao;
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private CampaignProductPricing campaignPricing;

    @Override
    public List<Product> products(ActivityOwnerVO owner, long afterId, int limit) {
        return adminDao.products(owner, afterId, limit).stream().map(this::toProduct).toList();
    }

    @Override
    public Product product(ActivityOwnerVO owner, ActivityDraftVO draft) {
        Sku sku = adminDao.product(owner, draft.goodsId(), draft.source(), draft.channel(), false);
        return sku == null ? null : toProduct(sku);
    }

    @Override
    public List<ManagedActivityEntity> list(ActivityOwnerVO owner, long afterId, int limit) {
        return adminDao.list(owner, afterId, limit).stream().map(this::toEntity).toList();
    }

    @Override
    public ManagedActivityEntity find(ActivityOwnerVO owner, long id) {
        ManagedActivity row = adminDao.find(owner, id, false);
        return row == null ? null : toEntity(row);
    }

    @Override
    @Transactional
    public long create(ActivityOwnerVO owner, ActivityDraftVO draft) {
        requireOrdinaryGameplay(lockMallGameplayPolicy(owner));
        return createDraft(owner, draft);
    }

    // 托管活动按已批准方案生效，直接调用商城活动接口时由公开写入方法检查当前授权。
    private long createDraft(ActivityOwnerVO owner, ActivityDraftVO draft) {
        ManagedActivity row = new ManagedActivity();
        row.setDraftJson(encode(draft));
        if (adminDao.create(owner, row) != 1 || row.getId() == null) {
            throw failure(ResponseCodeEnum.E0041);
        }
        return row.getId();
    }

    @Override
    @Transactional
    public boolean update(ActivityOwnerVO owner, long id, ActivityDraftVO draft) {
        requireOrdinaryGameplay(lockMallGameplayPolicy(owner));
        ManagedActivity row = new ManagedActivity();
        row.setId(id);
        row.setDraftJson(encode(draft));
        return adminDao.updateDraft(owner, row) == 1;
    }

    @Override
    @Transactional
    public long publish(ActivityOwnerVO owner, long id, ActivityDraftVO expectedDraft) {
        Integer gameplayMask = lockMallGameplayPolicy(owner);
        ManagedActivity row = adminDao.find(owner, id, true);
        if (row == null) {
            throw failure(ResponseCodeEnum.E0039);
        }
        if (ManagedActivityEntity.State.PUBLISHED.name().equals(row.getState())) {
            return row.getActivityId();
        }
        requireOrdinaryGameplay(gameplayMask);
        return publishDraft(owner, row, toEntity(row), expectedDraft);
    }

    private Integer lockMallGameplayPolicy(ActivityOwnerVO owner) {
        if (owner.isLegacy()) {
            return null;
        }
        adminDao.ensureGameplayPolicy(owner.getMallId());
        Integer mallPlayMask = adminDao.lockMallActivityPlayMask(owner.getMallId());
        if (mallPlayMask == null) {
            throw new IllegalStateException("未能锁定商城玩法设置");
        }
        return mallPlayMask;
    }

    private void requireOrdinaryGameplay(Integer gameplayMask) {
        if (gameplayMask != null && (gameplayMask & ORDINARY_GAMEPLAY_MASK) == 0) {
            throw failure(ResponseCodeEnum.E0057);
        }
    }

    @Override
    public boolean campaignMallEnabled(ActivityOwnerVO owner) {
        return Boolean.TRUE.equals(adminDao.campaignMallEnabled(owner.getMallId(), false));
    }

    @Override
    public boolean hasCampaignConflict(ActivityOwnerVO owner, ActivityDraftVO draft) {
        return adminDao.hasCampaignConflict(owner, draft.goodsId(), draft.source(), draft.channel(),
                draft.startTime(), draft.endTime());
    }

    @Override
    @Transactional
    public long publishCampaignProduct(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft) {
        adminDao.reserveCampaignProduct(submissionId);
        CampaignProduct publication = adminDao.findCampaignProductForUpdate(submissionId);
        if (publication.isOffline()) {
            throw failure(ResponseCodeEnum.E0041);
        }
        if (publication.getActivityId() != null) {
            if (!owner.getMallId().equals(publication.getMallId()) || !owner.getMerchantId().equals(publication.getMerchantId())) {
                throw failure(ResponseCodeEnum.E0041);
            }
            ManagedActivityEntity existing = find(owner, publication.getActivityId());
            if (existing == null || existing.state() != ManagedActivityEntity.State.PUBLISHED || !draft.equals(existing.draft())) {
                throw failure(ResponseCodeEnum.E0041);
            }
            return publication.getActivityId();
        }

        Instant now = Instant.now();
        if (draft.startTime().isAfter(now) || !draft.endTime().isAfter(now)) {
            throw failure(ResponseCodeEnum.E0041);
        }
        if (!Boolean.TRUE.equals(adminDao.campaignMallEnabled(owner.getMallId(), true))) {
            throw failure(ResponseCodeEnum.E0043);
        }
        long id = createDraft(owner, draft);
        ManagedActivity row = adminDao.find(owner, id, true);
        long activityId = publishDraft(owner, row, toEntity(row), draft);
        if (adminDao.recordCampaignPublication(submissionId, owner, activityId) != 1) {
            throw failure(ResponseCodeEnum.E0041);
        }
        return activityId;
    }

    @Override
    @Transactional
    public long publishCampaignOffer(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft,
                                     CampaignProductOfferVO offer) {
        adminDao.reserveCampaignProduct(submissionId);
        CampaignProduct publication = adminDao.findCampaignProductForUpdate(submissionId);
        if (publication.isOffline()) {
            throw failure(ResponseCodeEnum.E0041);
        }
        String request = encode(new CampaignPublicationIntent(draft.goodsId(), draft.startTime(), draft.endTime(),
                draft.validMinutes(), offer));
        if (publication.getActivityId() != null) {
            if (!owner.getMallId().equals(publication.getMallId()) || !owner.getMerchantId().equals(publication.getMerchantId())
                    || !matchesPublicationRequest(publication.getCampaignRequest(), request, "offer")) {
                throw failure(ResponseCodeEnum.E0041);
            }
            return publication.getActivityId();
        }
        Instant now = Instant.now();
        if (draft.startTime().isAfter(now) || !draft.endTime().isAfter(now)) {
            throw failure(ResponseCodeEnum.E0041);
        }
        if (!Boolean.TRUE.equals(adminDao.campaignMallEnabled(owner.getMallId(), true))) {
            throw failure(ResponseCodeEnum.E0043);
        }
        Sku sku = adminDao.product(owner, draft.goodsId(), draft.source(), draft.channel(), true);
        if (sku == null) {
            throw failure(ResponseCodeEnum.E0040);
        }
        if (Boolean.FALSE.equals(sku.getEnabled())) {
            throw new AppException(ResponseCodeEnum.E0040.getCode(), "商品已下架");
        }
        ActivityDraftVO priced = campaignPricing.price(owner, draft, offer, sku.getOriginalPrice());
        long id = createDraft(owner, priced);
        ManagedActivity row = adminDao.find(owner, id, true);
        long activityId = publishDraft(owner, row, toEntity(row), priced, sku, sku.getOriginalPrice());
        if (adminDao.recordCampaignOfferPublication(submissionId, owner, activityId, request) != 1) {
            throw failure(ResponseCodeEnum.E0041);
        }
        return activityId;
    }

    @Override
    @Transactional
    public long publish(String dailyId, ActivityOwnerVO owner, String goodsName, BigDecimal originalPrice,
                        ActivityDraftVO draft) {
        shopDailyDao.reserve(owner, dailyId);
        var publication = shopDailyDao.lock(owner, dailyId);
        if (publication.isStopped()) {
            throw failure(ResponseCodeEnum.E0041);
        }
        String request = encode(new ShopDailyPublicationIntent(goodsName, originalPrice, draft));
        if (publication.getActivityId() != null) {
            if (!matchesPublicationRequest(publication.getRequest(), request, "draft")) {
                throw failure(ResponseCodeEnum.E0041);
            }
            return publication.getActivityId();
        }

        Instant now = Instant.now();
        if (draft.startTime().isAfter(now) || !draft.endTime().isAfter(now)) {
            throw failure(ResponseCodeEnum.E0041);
        }
        if (!Boolean.TRUE.equals(adminDao.campaignMallEnabled(owner.getMallId(), true))) {
            throw failure(ResponseCodeEnum.E0043);
        }
        // 商品行锁与所有管理发布共用，已保存的原价只固定在本场活动上。
        Sku sku = lockDailySku(owner, draft, goodsName, originalPrice);
        long id = createDraft(owner, draft);
        ManagedActivity row = adminDao.find(owner, id, true);
        long activityId = publishDraft(owner, row, toEntity(row), draft, sku, originalPrice);
        if (shopDailyDao.record(owner, dailyId, activityId, request) != 1) {
            throw failure(ResponseCodeEnum.E0041);
        }
        return activityId;
    }

    @Override
    public boolean hasSaleConflict(ActivityOwnerVO owner, String skuId, Instant startTime, Instant endTime) {
        return adminDao.hasCampaignConflict(owner, skuId, ActivityOwnerVO.OPEN_SOURCE, ActivityOwnerVO.OPEN_CHANNEL,
                startTime, endTime);
    }

    @Override
    public Long findActivityId(String dailyId, ActivityOwnerVO owner) {
        return shopDailyDao.findActivityId(owner, dailyId);
    }

    @Override
    @Transactional
    public boolean stopSales(String dailyId, ActivityOwnerVO owner) {
        return stopSales(dailyId, owner, false);
    }

    @Override
    @Transactional
    public boolean stopSales(String dailyId, ActivityOwnerVO owner, boolean platformTakedown) {
        shopDailyDao.reserve(owner, dailyId);
        var publication = shopDailyDao.lock(owner, dailyId);
        if (publication.isStopped()) {
            blockVirtualCompletion(owner, publication.getActivityId(), platformTakedown);
            return publication.getActivityId() != null;
        }
        if (publication.getActivityId() != null) {
            ManagedActivity row = adminDao.find(owner, publication.getActivityId(), true);
            if (row == null || !offlineDraft(owner, row, platformTakedown)) {
                throw failure(ResponseCodeEnum.E0041);
            }
        }
        if (shopDailyDao.stop(owner, dailyId) != 1) {
            throw failure(ResponseCodeEnum.E0041);
        }
        return publication.getActivityId() != null;
    }

    private Sku lockDailySku(ActivityOwnerVO owner, ActivityDraftVO draft, String goodsName, BigDecimal originalPrice) {
        if (adminDao.product(owner, draft.goodsId(), draft.source(), draft.channel(), false) == null) {
            // 相同商品可能刚由另一条业务同步，由唯一键保护并重新锁定。
            try {
                if (adminDao.insertScopedProduct(owner, scopedSku(draft.goodsId(), goodsName, originalPrice, true)) != 1) {
                    throw failure(ResponseCodeEnum.E0041);
                }
            } catch (DuplicateKeyException ignored) {
                // 同归属商品可以继续。内部编号意外冲突时，后续读取不到归属商品并拒绝。
            }
        }
        Sku locked = adminDao.product(owner, draft.goodsId(), draft.source(), draft.channel(), true);
        if (locked == null) {
            throw failure(ResponseCodeEnum.E0040);
        }
        if (Boolean.FALSE.equals(locked.getEnabled())) {
            // 商城已在开场前确认该 SKU 当前可售，恢复已有内部商品记录。
            Sku verified = Sku.builder().externalGoodsId(draft.goodsId()).goodsName(goodsName)
                    .originalPrice(locked.getOriginalPrice()).enabled(true).build();
            if (adminDao.updateScopedProduct(owner, verified) != 1) {
                throw failure(ResponseCodeEnum.E0041);
            }
        }
        return locked;
    }

    private boolean matchesPublicationRequest(String previous, String candidate, String section) {
        if (candidate.equals(previous)) {
            return true;
        }
        if (previous == null) {
            return false;
        }
        try {
            JsonNode saved = objectMapper.readTree(previous);
            JsonNode current = objectMapper.readTree(candidate);
            if (saved.path(section) instanceof ObjectNode oldTerms
                    && current.path(section) instanceof ObjectNode newTerms) {
                JsonNode rule = newTerms.path("customerRule");
                if (!oldTerms.has("customerRule")
                        && (rule.isNull() || rule.equals(objectMapper.valueToTree(CustomerRuleVO.DEFAULT)))) {
                    // 升级前的发布快照没有此字段，允许原请求按新默认值重放。
                    oldTerms.set("customerRule", rule);
                }
                // 旧请求使用单个标签，新请求使用集合。相同规则可以重放。
                if (!readAudienceRule(oldTerms).equals(readAudienceRule(newTerms))) {
                    return false;
                }
                var audienceFields = List.of("requiredAudienceTagId", "requiredAudienceTagIds", "audienceTagMatchMode");
                oldTerms.remove(audienceFields);
                newTerms.remove(audienceFields);
            }
            return saved.equals(current);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法读取活动发布参数", e);
        }
    }

    private ActivityAudienceRuleVO readAudienceRule(ObjectNode terms) throws JsonProcessingException {
        JsonNode ids = terms.get("requiredAudienceTagIds");
        List<String> configured = ids == null || ids.isNull() ? null
                : Arrays.asList(objectMapper.treeToValue(ids, String[].class));
        return ActivityAudienceRuleVO.resolve(terms.path("requiredAudienceTagId").textValue(),
                configured, terms.path("audienceTagMatchMode").textValue());
    }

    private record ShopDailyPublicationIntent(String goodsName, BigDecimal originalPrice, ActivityDraftVO draft) {}

    private record CampaignPublicationIntent(String goodsId, Instant startTime, Instant endTime, Integer validMinutes,
                                             CampaignProductOfferVO offer) {}

    private long publishDraft(ActivityOwnerVO owner, ManagedActivity row, ManagedActivityEntity current,
                              ActivityDraftVO expectedDraft) {
        Sku sku = adminDao.product(owner, expectedDraft.goodsId(), expectedDraft.source(), expectedDraft.channel(), true);
        if (sku == null) {
            throw failure(ResponseCodeEnum.E0040);
        }
        return publishDraft(owner, row, current, expectedDraft, sku, null);
    }

    private long publishDraft(ActivityOwnerVO owner, ManagedActivity row, ManagedActivityEntity current,
                              ActivityDraftVO expectedDraft, Sku sku, BigDecimal snapshotOriginalPrice) {
        long id = row.getId();
        if (current.state() != ManagedActivityEntity.State.DRAFT || !expectedDraft.equals(current.draft())
                || !expectedDraft.endTime().isAfter(Instant.now())) {
            throw failure(ResponseCodeEnum.E0041);
        }
        BigDecimal originalPrice = snapshotOriginalPrice == null ? sku.getOriginalPrice() : snapshotOriginalPrice;
        List<GroupBuyTierVO> tiers = GroupBuyTierVO.validate(expectedDraft.tiers(), originalPrice);
        if (Boolean.TRUE.equals(expectedDraft.skipGroupEnabled())
                && !GroupBuyPrice.isValidOffer(expectedDraft.skipGroupPrice(), originalPrice)) {
            throw failure(ResponseCodeEnum.E0044);
        }
        CustomerRuleVO customerRule = expectedDraft.customerRule();
        SCSkuActivity mapping = SCSkuActivity.builder().activityId(id).goodsId(sku.getGoodsId())
                .source(sku.getSource()).channel(sku.getChannel()).tiersJson(encode(tiers))
                .skipGroupPrice(Boolean.TRUE.equals(expectedDraft.skipGroupEnabled()) ? expectedDraft.skipGroupPrice() : null)
                .eligibilityShopId(expectedDraft.eligibilityShopId())
                .customerNewDays(customerRule == null ? null : customerRule.newCustomerDays())
                .customerMaxCompletedOrders(customerRule == null ? null : customerRule.maxCompletedOrders())
                .campaignOriginalPrice(snapshotOriginalPrice).build();

        try {
            Activity activity = Activity.builder().activityId(id).activityName(expectedDraft.name())
                    .mallId(owner.getMallId()).merchantId(owner.getMerchantId())
                    .takeLimitCount(expectedDraft.userLimit()).validTime(expectedDraft.validMinutes())
                    .target(tiers.isEmpty() ? 1 : tiers.get(0).targetCount()).startTime(Date.from(expectedDraft.startTime()))
                    .endTime(Date.from(expectedDraft.endTime()))
                    .requiredAudienceTagId(expectedDraft.requiredAudienceTagId())
                    .requiredAudienceTagIds(String.join(",", expectedDraft.requiredAudienceTagIds()))
                    .audienceTagMatchMode(expectedDraft.audienceTagMatchMode()).build();
            if (activityDao.insertManaged(activity) != 1) {
                throw failure(ResponseCodeEnum.E0042);
            }
            if (adminDao.findMappedActivity(owner, mapping) == null) {
                if (adminDao.insertMapping(owner, mapping) != 1) {
                    throw failure(ResponseCodeEnum.E0042);
                }
            } else if (adminDao.replaceInactiveMapping(owner, mapping) != 1) {
                throw failure(ResponseCodeEnum.E0042);
            }
        } catch (DuplicateKeyException e) {
            throw failure(ResponseCodeEnum.E0042);
        }
        row.setActivityId(id);
        row.setState(ManagedActivityEntity.State.PUBLISHED.name());
        if (adminDao.changeState(owner, row) != 1) {
            throw failure(ResponseCodeEnum.E0041);
        }
        return id;
    }

    @Override
    @Transactional
    public void offlineCampaignProduct(long submissionId) {
        offlineCampaignProduct(submissionId, false);
    }

    @Override
    @Transactional
    public void offlineCampaignProduct(long submissionId, boolean platformTakedown) {
        // 即使活动尚未生成也保留关闭记录，阻止晚到的发布请求。
        adminDao.reserveCampaignProduct(submissionId);
        CampaignProduct publication = adminDao.findCampaignProductForUpdate(submissionId);
        if (publication.getActivityId() != null && (!publication.isOffline() || platformTakedown)) {
            ActivityOwnerVO owner = ActivityOwnerVO.merchant(publication.getMallId(), publication.getMerchantId());
            ManagedActivity row = adminDao.find(owner, publication.getActivityId(), true);
            if (row == null || !offlineDraft(owner, row, platformTakedown)) {
                throw failure(ResponseCodeEnum.E0041);
            }
        }
        if (!publication.isOffline() && adminDao.cancelCampaignProduct(submissionId) != 1) {
            throw failure(ResponseCodeEnum.E0041);
        }
    }

    @Override
    @Transactional
    public boolean offline(ActivityOwnerVO owner, long id) {
        return offline(owner, id, false);
    }

    @Override
    @Transactional
    public boolean offline(ActivityOwnerVO owner, long id, boolean platformTakedown) {
        ManagedActivity row = adminDao.find(owner, id, true);
        if (row == null) {
            throw failure(ResponseCodeEnum.E0039);
        }
        if (row.getActivityId() != null && (adminDao.isCampaignActivity(row.getActivityId())
                || adminDao.isShopDailyActivity(row.getActivityId()))) {
            throw failure(ResponseCodeEnum.E0041);
        }
        return offlineDraft(owner, row, platformTakedown);
    }

    private boolean offlineDraft(ActivityOwnerVO owner, ManagedActivity row, boolean platformTakedown) {
        if (ManagedActivityEntity.State.OFFLINE.name().equals(row.getState())) {
            blockVirtualCompletion(owner, row.getActivityId(), platformTakedown);
            return true;
        }
        if (!ManagedActivityEntity.State.PUBLISHED.name().equals(row.getState())) {
            return false;
        }
        if (adminDao.stopManagedOpening(owner, row.getActivityId()) != 1) {
            throw failure(ResponseCodeEnum.E0041);
        }
        groupBuyTeamDao.stopActivityTeamSales(owner, row.getActivityId());
        blockVirtualCompletion(owner, row.getActivityId(), platformTakedown);
        row.setState(ManagedActivityEntity.State.OFFLINE.name());
        if (adminDao.changeState(owner, row) != 1) {
            throw failure(ResponseCodeEnum.E0041);
        }
        return true;
    }

    private void blockVirtualCompletion(ActivityOwnerVO owner, Long activityId, boolean platformTakedown) {
        if (platformTakedown && activityId != null) {
            groupBuyTeamDao.blockActivityVirtualCompletion(owner, activityId);
        }
    }

    @Override
    @Transactional
    public void syncProduct(ActivityOwnerVO owner, String goodsId, String name, BigDecimal originalPrice) {
        syncProduct(owner, goodsId, name, originalPrice, null);
    }

    @Override
    @Transactional
    public void syncProduct(ActivityOwnerVO owner, String goodsId, String name, BigDecimal originalPrice, Boolean enabled) {
        Sku sku = scopedSku(goodsId, name, originalPrice, enabled);
        try {
            if (adminDao.insertScopedProduct(owner, sku) != 1) {
                throw failure(ResponseCodeEnum.E0041);
            }
        } catch (DuplicateKeyException e) {
            // 作用域内已有同商品时才允许同步，不使用命中任意唯一键的更新语句。
            Sku existing = adminDao.product(owner, goodsId, sku.getSource(), sku.getChannel(), true);
            if (existing == null) {
                throw failure(ResponseCodeEnum.E0042);
            }
            if (!name.equals(existing.getGoodsName()) || originalPrice.compareTo(existing.getOriginalPrice()) != 0
                    || enabled != null && !enabled.equals(existing.getEnabled())) {
                if (adminDao.updateScopedProduct(owner, sku) != 1) {
                    throw failure(ResponseCodeEnum.E0041);
                }
            }
        }
    }

    private Sku scopedSku(String goodsId, String name, BigDecimal originalPrice, Boolean enabled) {
        // 中台生成内部商品号，保留不同商城或商家使用相同外部商品号的能力。
        String internalGoodsId = "gb" + UUID.randomUUID().toString().replace("-", "").substring(0, 30);
        return Sku.builder().goodsId(internalGoodsId).externalGoodsId(goodsId)
                .goodsName(name).originalPrice(originalPrice).enabled(enabled)
                .source(ActivityOwnerVO.OPEN_SOURCE).channel(ActivityOwnerVO.OPEN_CHANNEL).build();
    }

    private Product toProduct(Sku sku) {
        String goodsId = sku.getExternalGoodsId() == null ? sku.getGoodsId() : sku.getExternalGoodsId();
        return new Product(sku.getId(), goodsId, sku.getGoodsName(), sku.getSource(), sku.getChannel(),
                sku.getOriginalPrice(), sku.getEnabled());
    }

    private ManagedActivityEntity toEntity(ManagedActivity row) {
        try {
            return new ManagedActivityEntity(row.getId(), row.getActivityId(), ManagedActivityEntity.State.valueOf(row.getState()),
                    objectMapper.readValue(row.getDraftJson(), ActivityDraftVO.class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法读取活动草稿 " + row.getId(), e);
        }
    }

    private String encode(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法保存活动配置", e);
        }
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
