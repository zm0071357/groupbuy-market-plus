package groupbuy.market.plus.domain.activity.service.admin;

import groupbuy.market.plus.domain.activity.adapter.port.ActivitySkuVerificationPort;
import groupbuy.market.plus.domain.activity.adapter.repository.ActivityAdminRepository;
import groupbuy.market.plus.domain.activity.model.entity.ManagedActivityEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyPrice;
import groupbuy.market.plus.domain.activity.model.valobj.VerifiedActivitySkuVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

/** 后台草稿、预览、发布和下架用例。 */
@Service
public class ActivityAdminService {

    private static final Pattern MALL_SKU_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,31}");
    private static final BigDecimal MAX_PRODUCT_PRICE = new BigDecimal("999999.99");

    @Resource
    private ActivityAdminRepository repository;

    @Resource
    private ActivitySkuVerificationPort skuVerification;

    /** 查询商品供运营选择。 */
    public List<ActivityAdminRepository.Product> products(long afterId, int limit) {
        return products(ActivityOwnerVO.LEGACY, afterId, limit);
    }

    /** 按归属及游标查询可供选择的商品。 */
    public List<ActivityAdminRepository.Product> products(ActivityOwnerVO owner, long afterId, int limit) {
        validatePage(afterId, limit);
        return repository.products(owner, afterId, limit);
    }

    /** 查询后台活动列表。 */
    public List<ManagedActivityEntity> list(long afterId, int limit) {
        return list(ActivityOwnerVO.LEGACY, afterId, limit);
    }

    /** 按归属及游标查询活动草稿和发布状态。 */
    public List<ManagedActivityEntity> list(ActivityOwnerVO owner, long afterId, int limit) {
        validatePage(afterId, limit);
        return repository.list(owner, afterId, limit);
    }

    /** 查询一条运营活动记录。 */
    public ManagedActivityEntity detail(long id) {
        return detail(ActivityOwnerVO.LEGACY, id);
    }

    /** 查询归属内的活动记录，其他记录与不存在的记录统一处理。 */
    public ManagedActivityEntity detail(ActivityOwnerVO owner, long id) {
        ManagedActivityEntity activity = repository.find(owner, id);
        if (activity == null) {
            throw failure(ResponseCodeEnum.E0039);
        }
        return activity;
    }

    /** 使用真实商品的原价校验并预览配置。 */
    public ActivityDraftVO preview(ActivityDraftVO draft) {
        return preview(ActivityOwnerVO.LEGACY, draft);
    }

    /** 按当前归属的商品原价校验草稿，商城草稿实时复核。 */
    public ActivityDraftVO preview(ActivityOwnerVO owner, ActivityDraftVO draft) {
        if (owner.isLegacy()) {
            return previewCatalogProduct(owner, draft);
        }
        validateDraftShape(draft);
        return normalizeDraft(draft, verifySku(owner, draft.goodsId()).originalPrice());
    }

    ActivityDraftVO previewCatalogProduct(ActivityOwnerVO owner, ActivityDraftVO draft) {
        validateDraftShape(draft);
        ActivityAdminRepository.Product product = repository.product(owner, draft);
        if (product == null || Boolean.FALSE.equals(product.enabled())) {
            throw failure(ResponseCodeEnum.E0040);
        }
        return normalizeDraft(draft, product.originalPrice());
    }

    ActivityDraftVO normalizeCampaignDraft(ActivityDraftVO draft) {
        validateDraftShape(draft);
        // 幂等重试无需读取商品现价，首次发布时会用锁定的商品原价重新校验。
        return normalizeDraft(draft, MAX_PRODUCT_PRICE);
    }

    private ActivityDraftVO normalizeDraft(ActivityDraftVO draft, BigDecimal originalPrice) {
        boolean skipGroupEnabled = Boolean.TRUE.equals(draft.skipGroupEnabled());
        if (skipGroupEnabled && draft.oldBringsNewEnabled()) {
            throw failure(ResponseCodeEnum.E0050);
        }
        if (skipGroupEnabled && !GroupBuyPrice.isValidOffer(draft.skipGroupPrice(), originalPrice)
                || !skipGroupEnabled && draft.skipGroupPrice() != null) {
            throw failure(ResponseCodeEnum.E0044);
        }
        return new ActivityDraftVO(draft.name().strip(), draft.goodsId(), draft.source(), draft.channel(),
                draft.startTime(), draft.endTime(), draft.validMinutes(), draft.userLimit(),
                GroupBuyTierVO.validate(draft.tiers(), originalPrice), skipGroupEnabled,
                skipGroupEnabled ? draft.skipGroupPrice().setScale(2) : null, draft.eligibilityShopId(), draft.customerRule(),
                draft.requiredAudienceTagId(), draft.requiredAudienceTagIds(), draft.audienceTagMatchMode());
    }

    void validateCampaignOfferDraft(ActivityDraftVO draft) {
        validateDraftShape(draft, true);
    }

    private void validateDraftShape(ActivityDraftVO draft) {
        validateDraftShape(draft, false);
    }

    private void validateDraftShape(ActivityDraftVO draft, boolean deferredPrice) {
        if (draft == null || !text(draft.name(), deferredPrice ? 100 : 64) || !text(draft.goodsId(), 32)
                || !text(draft.source(), 16) || !text(draft.channel(), 16)
                || draft.eligibilityShopId() != null && !ActivityOwnerVO.isValidShopId(draft.eligibilityShopId())
                || draft.startTime() == null || draft.endTime() == null || !draft.startTime().isBefore(draft.endTime())
                || draft.validMinutes() == null || draft.validMinutes() < 1 || draft.validMinutes() > 10080
                || draft.userLimit() == null || draft.userLimit() < 1 || draft.userLimit() > 10000
                || draft.tiers() == null || (!deferredPrice && draft.tiers().isEmpty()) || draft.tiers().size() > 10
                || draft.tiers().stream().anyMatch(tier -> tier != null && tier.targetCount() != null && tier.targetCount() > 10000)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    /** 保存新草稿。 */
    public long create(ActivityDraftVO draft) {
        return create(ActivityOwnerVO.LEGACY, draft);
    }

    /** 校验并保存归属内的新活动草稿。 */
    public long create(ActivityOwnerVO owner, ActivityDraftVO draft) {
        return repository.create(owner, preview(owner, draft));
    }

    /** 保存草稿配置，发布后的活动配置保持稳定。 */
    public void update(long id, ActivityDraftVO draft) {
        update(ActivityOwnerVO.LEGACY, id, draft);
    }

    /** 更新归属内仍可编辑的草稿。 */
    public void update(ActivityOwnerVO owner, long id, ActivityDraftVO draft) {
        if (!repository.update(owner, id, preview(owner, draft))) {
            throw failure(ResponseCodeEnum.E0041);
        }
    }

    /** 在事务中创建活动和商品映射，开始时间到达后可开团。 */
    public long publish(long id) {
        return publish(ActivityOwnerVO.LEGACY, id);
    }

    /** 发布归属内的草稿，重复发布返回原活动编号。 */
    public long publish(ActivityOwnerVO owner, long id) {
        ManagedActivityEntity activity = detail(owner, id);
        if (activity.state() == ManagedActivityEntity.State.PUBLISHED) {
            return activity.activityId();
        }
        if (activity.state() != ManagedActivityEntity.State.DRAFT || !activity.draft().endTime().isAfter(Instant.now())) {
            throw failure(ResponseCodeEnum.E0041);
        }
        ActivityDraftVO draft = activity.draft();
        if (owner.isLegacy()) {
            preview(owner, draft);
            return repository.publish(owner, id, draft, null);
        }
        validateDraftShape(draft);
        VerifiedActivitySkuVO verifiedSku = verifySku(owner, draft.goodsId());
        normalizeDraft(draft, verifiedSku.originalPrice());
        return repository.publish(owner, id, draft, verifiedSku);
    }

    /** 下架已发布活动。 */
    public void offline(long id) {
        offline(ActivityOwnerVO.LEGACY, id);
    }

    /** 停止归属内已发布的活动开放新组队。 */
    public void offline(ActivityOwnerVO owner, long id) {
        if (!repository.offline(owner, id)) {
            throw failure(ResponseCodeEnum.E0041);
        }
    }

    /** 平台违规下架归属内的活动，保留已有团的真实支付补报。 */
    public void platformTakedown(ActivityOwnerVO owner, long id) {
        if (!repository.offline(owner, id, true)) {
            throw failure(ResponseCodeEnum.E0041);
        }
    }

    private VerifiedActivitySkuVO verifySku(ActivityOwnerVO owner, String goodsId) {
        if (!MALL_SKU_ID.matcher(goodsId).matches()) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        VerifiedActivitySkuVO sku = skuVerification.verifySellableSku(owner, goodsId);
        if (sku == null) {
            throw failure(ResponseCodeEnum.E0040);
        }
        if (sku.name() == null || sku.name().isBlank()
                || sku.name().codePointCount(0, sku.name().length()) > 128
                || sku.name().codePoints().anyMatch(Character::isISOControl)
                || !GroupBuyPrice.isValidOffer(sku.originalPrice(), MAX_PRODUCT_PRICE)) {
            throw failure(ResponseCodeEnum.E0060);
        }
        return new VerifiedActivitySkuVO(sku.name(), sku.originalPrice().setScale(2));
    }

    private void validatePage(long afterId, int limit) {
        if (afterId < 0 || limit < 1 || limit > 100) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    private boolean text(String text, int limit) {
        return text != null && !text.isBlank() && text.length() <= limit && text.equals(text.strip());
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
