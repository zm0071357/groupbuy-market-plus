package groupbuy.ops.domain.campaign;

import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static groupbuy.ops.domain.campaign.CampaignSubmission.Status.*;

/** 管理店铺商品提报、审核和到期后发布。 */
@Service
public class CampaignSubmissionService {
    private final CampaignRepository repository;
    private final CampaignService campaigns;
    private final CampaignProductPort product;
    private final SystemRepository audit;

    public CampaignSubmissionService(CampaignRepository repository, CampaignService campaigns, CampaignProductPort product,
                                     SystemRepository audit) {
        this.repository = repository;
        this.campaigns = campaigns;
        this.product = product;
        this.audit = audit;
    }

    /** 运营按活动或审核状态查看待办。 */
    public List<CampaignSubmission> list(long afterId, int limit, Long campaignId, CampaignSubmission.Status status) {
        CampaignService.validatePage(afterId, limit);
        return repository.submissions(afterId, limit, campaignId, status);
    }

    /** 查到一个报名及其处理结果。 */
    public CampaignSubmission detail(long id) {
        CampaignSubmission result = repository.submission(id, false);
        if (result == null) throw new OpsException(OpsError.NOT_FOUND);
        return result;
    }

    /** 商家只能查自己获得授权的店铺。 */
    public CampaignSubmission detail(long id, String mallId, String merchantId) {
        requireScope(mallId, merchantId);
        CampaignSubmission result = detail(id);
        if (!result.mallId().equals(mallId) || !result.merchantId().equals(merchantId)) {
            throw new OpsException(OpsError.NOT_FOUND);
        }
        return result;
    }

    /** 提报已同步商品，相同价格的重复提交回放原记录。 */
    @Transactional
    public CampaignSubmission submit(long campaignId, String mallId, String merchantId, String actorId,
                                     String goodsId, BigDecimal memberPrice) {
        requireScope(mallId, merchantId);
        if (!CampaignService.validText(goodsId, 32) || memberPrice == null
                || memberPrice.scale() > 2 || memberPrice.signum() <= 0
                || memberPrice.compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "商品或拼团价不合法");
        }
        Campaign campaign = campaigns.require(campaignId, true);
        CampaignSubmission existing = repository.submission(campaignId, mallId, merchantId, goodsId);
        if (!campaign.draft().mallIds().contains(mallId)) throw new OpsException(OpsError.NOT_FOUND);
        if (existing != null && existing.status() != REJECTED) {
            if (existing.memberPrice().compareTo(memberPrice) == 0) return existing;
            throw new OpsException(OpsError.CONFLICT, "请等待当前报名的处理结果");
        }
        Instant now = Instant.now();
        if (campaign.status() != Campaign.Status.PUBLISHED || now.isBefore(campaign.draft().registrationStart())
                || !now.isBefore(campaign.draft().registrationEnd())) {
            throw new OpsException(OpsError.CONFLICT, "当前不在报名时间内");
        }
        long id;
        if (existing == null) {
            id = repository.createSubmission(campaignId, mallId, merchantId, goodsId, memberPrice, actorId);
        } else {
            id = existing.id();
            repository.resubmit(id, memberPrice, actorId);
        }
        CampaignSubmission submission = detail(id);
        product.preview(id, toProduct(campaign, submission));
        return submission;
    }

    /** 审核通过后等待统一生效，驳回时记录可向商家展示的原因。 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CampaignSubmission review(long id, long actor, boolean approved, String reason) {
        Campaign campaign = campaigns.require(detail(id).campaignId(), true);
        CampaignSubmission submission = repository.submission(id, true);
        if (approved && (submission.status() == APPROVED || submission.status() == ACTIVE)) return submission;
        if (!approved && submission.status() == REJECTED) return submission;
        if (submission.status() != PENDING || campaign.status() != Campaign.Status.PUBLISHED
                || !campaign.draft().endTime().isAfter(Instant.now())) {
            throw new OpsException(OpsError.CONFLICT);
        }
        if (!approved) {
            if (!CampaignService.validText(reason, 500)) throw new OpsException(OpsError.INVALID_PARAMETER);
        } else {
            repository.lockProduct(submission);
            if (repository.hasCompetingApproval(campaign, submission)) {
                throw new OpsException(OpsError.CONFLICT, "该商品已有时段重叠的活动报名");
            }
            product.preview(id, toProduct(campaign, submission));
        }
        repository.updateSubmission(id, approved ? APPROVED : REJECTED, approved ? null : reason.strip(), null, null);
        audit.appendAudit(actor, approved ? "APPROVE_CAMPAIGN_PRODUCT" : "REJECT_CAMPAIGN_PRODUCT", Long.toString(id), "SUCCESS");
        return detail(id);
    }

    /** 查询任务本轮需要处理的报名编号。 */
    public List<Long> due() {
        Instant now = Instant.now();
        repository.expireCampaigns(now);
        return repository.due(now, 50);
    }

    /** 按报名编号幂等发布或下架，核心超时时保留原状态供任务复核。 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reconcile(long id) {
        Campaign campaign = campaigns.require(detail(id).campaignId(), true);
        CampaignSubmission submission = repository.submission(id, true);
        Instant now = Instant.now();
        if (repository.retryDeferred(id, now)) return;
        boolean closing = campaign.status() == Campaign.Status.ENDING || campaign.status() == Campaign.Status.ENDED;
        try {
            if (submission.status() == PENDING && (closing
                    || !now.isBefore(campaign.draft().endTime()))) {
                repository.updateSubmission(id, FAILED, "活动结束时尚未通过审核", null, null);
            } else if (closing && (submission.status() == APPROVED || submission.status() == ACTIVE)) {
                product.offline(id);
                repository.updateSubmission(id, OFFLINE, "平台活动已结束", submission.activityId(), null);
                audit.appendAudit(0, "OFFLINE_CAMPAIGN_PRODUCT", Long.toString(id), "SUCCESS");
                if (campaign.status() == Campaign.Status.ENDING && !repository.hasPublishedProducts(campaign.id())) {
                    repository.updateStatus(campaign.id(), Campaign.Status.ENDED);
                }
            } else if (submission.status() == APPROVED && campaign.status() == Campaign.Status.PUBLISHED
                    && !now.isBefore(campaign.draft().startTime())) {
                // 已成功发布的请求可在活动到期后重放，避免把结果未知的报名误标为失败。
                long activityId = product.publish(id, toProduct(campaign, submission));
                repository.updateSubmission(id, ACTIVE, null, activityId, null);
                audit.appendAudit(0, "PUBLISH_CAMPAIGN_PRODUCT", Long.toString(id), "SUCCESS");
            }
        } catch (OpsException failure) {
            boolean retry = closing || failure.getError() == OpsError.CORE_UNAVAILABLE
                    || failure.getError() == OpsError.CORE_WRITE_UNCERTAIN
                    || failure.getError() == OpsError.CONFLICT && now.isBefore(campaign.draft().startTime().plusSeconds(10));
            repository.updateSubmission(id, retry ? submission.status() : FAILED, failure.getMessage(),
                    submission.activityId(), retry ? now.plusSeconds(30) : null);
        }
    }

    /** 待审核报名总数。 */
    public long pendingCount() {
        return repository.count(PENDING);
    }

    private static CampaignProductPort.Product toProduct(Campaign campaign, CampaignSubmission submission) {
        Campaign.Draft d = campaign.draft();
        return new CampaignProductPort.Product(submission.mallId(), submission.merchantId(), submission.goodsId(),
                d.name(), d.startTime(), d.endTime(), d.targetCount(), submission.memberPrice(), d.validMinutes());
    }

    private static void requireScope(String mallId, String merchantId) {
        if (!CampaignService.validText(mallId, 32) || !CampaignService.validText(merchantId, 64)) {
            throw new OpsException(OpsError.FORBIDDEN);
        }
    }
}
