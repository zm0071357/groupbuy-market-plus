package groupbuy.market.plus.domain.activity.service.admin;

import groupbuy.market.plus.domain.activity.adapter.repository.ActivityAdminRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.Instant;
import java.util.List;

/** 将运营平台的商品报名校验、发布和下架为归属内普通拼团。 */
@Service
public class CampaignProductService {

    @Resource
    private ActivityAdminService activityService;

    @Resource
    private ActivityAdminRepository repository;

    @Resource
    private CampaignProductPricing pricing;

    /** 查询归属内可提报商品。 */
    public List<ActivityAdminRepository.Product> catalog(ActivityOwnerVO owner, long afterId, int limit) {
        return activityService.products(owner, afterId, limit);
    }

    /** 预览扩展报价，不占用商品映射。 */
    public void preview(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft, CampaignProductOfferVO offer) {
        requireSubmission(submissionId);
        activityService.validateCampaignOfferDraft(draft);
        CampaignProductOfferVO normalized = pricing.normalize(offer);
        if (!repository.campaignMallEnabled(owner)) {
            throw failure(ResponseCodeEnum.E0043);
        }
        ActivityAdminRepository.Product product = repository.product(owner, draft);
        if (product == null) {
            throw failure(ResponseCodeEnum.E0040);
        }
        if (Boolean.FALSE.equals(product.enabled())) {
            throw new AppException(ResponseCodeEnum.E0040.getCode(), "商品已下架");
        }
        pricing.price(owner, draft, normalized, product.originalPrice());
        if (!draft.endTime().isAfter(Instant.now())) {
            throw failure(ResponseCodeEnum.E0041);
        }
        if (repository.hasCampaignConflict(owner, draft)) {
            throw failure(ResponseCodeEnum.E0042);
        }
    }

    /** 交给持久化事务锁定商品并按实价发布，重试复用原活动。 */
    public long publish(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft, CampaignProductOfferVO offer) {
        requireSubmission(submissionId);
        activityService.validateCampaignOfferDraft(draft);
        return repository.publishCampaignOffer(submissionId, owner, draft, pricing.normalize(offer));
    }

    /** 只校验规则和冲突，不占用商品映射。 */
    public void preview(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft) {
        requireSubmission(submissionId);
        if (!repository.campaignMallEnabled(owner)) {
            throw failure(ResponseCodeEnum.E0043);
        }
        ActivityDraftVO validated = activityService.previewCatalogProduct(owner, draft);
        if (!validated.endTime().isAfter(Instant.now())) {
            throw failure(ResponseCodeEnum.E0041);
        }
        if (repository.hasCampaignConflict(owner, validated)) {
            throw failure(ResponseCodeEnum.E0042);
        }
    }

    /** 校验报价格式并发布，取得锁后再核对商品现价与映射。 */
    public long publish(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft) {
        requireSubmission(submissionId);
        ActivityDraftVO normalized = activityService.normalizeCampaignDraft(draft);
        return repository.publishCampaignProduct(submissionId, owner, normalized);
    }

    /** 根据报名标识下架已有活动或取消尚未发布的报名。 */
    public void offline(long submissionId) {
        requireSubmission(submissionId);
        repository.offlineCampaignProduct(submissionId);
    }

    /** 停止报名商品售卖并禁止未成团组队虚拟成团。 */
    public void platformTakedown(long submissionId) {
        requireSubmission(submissionId);
        repository.offlineCampaignProduct(submissionId, true);
    }

    private void requireSubmission(long submissionId) {
        if (submissionId <= 0) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
