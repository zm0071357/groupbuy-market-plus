package groupbuy.market.plus.domain.activity.service.admin;

import groupbuy.market.plus.domain.activity.adapter.repository.ActivityAdminRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.Instant;

/** 将运营平台的商品报名校验、发布和下架为归属内普通拼团。 */
@Service
public class CampaignProductService {

    @Resource
    private ActivityAdminService activityService;

    @Resource
    private ActivityAdminRepository repository;

    /** 只校验规则和冲突，不占用商品映射。 */
    public void preview(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft) {
        requireSubmission(submissionId);
        if (!repository.campaignMallEnabled(owner)) {
            throw failure(ResponseCodeEnum.E0043);
        }
        ActivityDraftVO validated = activityService.preview(owner, draft);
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

    private void requireSubmission(long submissionId) {
        if (submissionId <= 0) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
