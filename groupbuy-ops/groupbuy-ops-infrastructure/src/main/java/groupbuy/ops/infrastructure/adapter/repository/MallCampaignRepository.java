package groupbuy.ops.infrastructure.adapter.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ICampaignRepository;
import groupbuy.ops.infrastructure.dao.ICampaignDao;
import groupbuy.ops.infrastructure.dao.ICampaignDao.CampaignRow;
import groupbuy.ops.infrastructure.dao.ICampaignDao.SubmissionRow;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class MallCampaignRepository implements ICampaignRepository {
    private final ICampaignDao dao;
    private final ObjectMapper mapper;

    public MallCampaignRepository(ICampaignDao dao, ObjectMapper mapper) {
        this.dao = dao;
        this.mapper = mapper;
    }

    @Override
    public List<Access> access(long accountId) {
        return dao.access(accountId, Long.toString(accountId));
    }

    @Override
    public List<Grant> grants(String mallId, long after, int limit) {
        return dao.grants(mallId, after, limit);
    }

    @Override
    public boolean accountExists(long accountId) {
        return dao.accountExists(accountId);
    }

    @Override
    public void saveGrant(String mallId, Grant grant) {
        dao.saveGrant(mallId, grant);
    }

    @Override
    public void lockMall(String mallId) {
        dao.reserveGuard(mallId);
        dao.lockMall(mallId);
    }

    @Override
    public boolean overlaps(Campaign campaign) {
        return dao.overlaps(campaign);
    }

    @Override
    public long insertCampaign(String mallId, Draft draft) {
        Map<String, Object> row = new HashMap<>(Map.of("mallId", mallId, "draft", draft, "rules", json(draft.rules())));
        dao.insertCampaign(row);
        return ((Number) row.get("id")).longValue();
    }

    @Override
    public Campaign find(String mallId, long id, boolean lock) {
        return campaign(dao.find(mallId, id, lock));
    }

    @Override
    public List<Campaign> campaigns(String mallId, long after, int limit, boolean publicOnly) {
        return dao.campaigns(mallId, after, limit, publicOnly).stream().map(this::campaign).toList();
    }

    @Override
    public void updateCampaign(Campaign campaign) {
        dao.updateCampaign(campaign, json(campaign.draft().rules()));
    }

    @Override
    public Submission findSubmission(String mallId, long campaignId, long id, boolean lock) {
        return submission(dao.findSubmission(mallId, campaignId, id, lock));
    }

    @Override
    public Submission findProduct(String mallId, long campaignId, long shopId, String goodsId) {
        return submission(dao.findProduct(mallId, campaignId, shopId, goodsId));
    }

    @Override
    public Submission findScopedSkuForUpdate(String mallId, String merchantId, long campaignId, String skuId) {
        return submission(dao.findScopedSkuForUpdate(mallId, merchantId, campaignId, skuId));
    }

    @Override
    public long insertSubmission(Campaign campaign, long shopId, String merchantId, long actorId, Offer offer) {
        Map<String, Object> row = new HashMap<>(Map.of("campaign", campaign, "shopId", shopId, "merchantId", merchantId,
                "actorId", Long.toString(actorId), "goodsId", offer.goodsId(), "offer", json(offer)));
        dao.insertSubmission(row);
        return ((Number) row.get("id")).longValue();
    }

    @Override
    public List<Submission> submissions(String mallId, long campaignId, Long shopId, long after, int limit) {
        return dao.submissions(mallId, campaignId, shopId, after, limit).stream().map(this::submission).toList();
    }

    @Override
    public void revise(Submission application, Offer offer) {
        dao.revise(application, json(offer));
    }

    @Override
    public boolean transition(Submission application, SubmissionStatus status, String reason, Long activityId,
                              boolean needsOffline, Instant retryAfter) {
        return dao.transition(application, status, reason, activityId, needsOffline, retryAfter) == 1;
    }

    @Override
    public void closeCampaignSubmissions(Campaign campaign, Instant now) {
        dao.closeCampaignSubmissions(campaign, now);
    }

    @Override
    public void expireAudits(Instant now) {
        dao.expireAudits(now);
    }

    @Override
    public List<Submission> duePublishing(Instant now, int limit) {
        return dao.duePublishing(now, limit).stream().map(this::submission).toList();
    }

    @Override
    public List<Submission> dueOffline(Instant now, int limit) {
        return dao.dueOffline(now, limit).stream().map(this::submission).toList();
    }

    @Override
    public List<Campaign> dueEnding(Instant now, int limit) {
        return dao.dueEnding(now, limit).stream().map(this::campaign).toList();
    }

    private Campaign campaign(CampaignRow row) {
        if (row == null) {
            return null;
        }
        Draft draft = new Draft(row.name(), row.description(), row.enrollStart(), row.enrollEnd(), row.startAt(),
                row.endAt(), fromJson(row.rules(), Rules.class));
        return new Campaign(row.id(), row.mallId(), draft, row.status());
    }

    private Submission submission(SubmissionRow row) {
        if (row == null) {
            return null;
        }
        return new Submission(row.id(), row.campaignId(), row.mallId(), row.shopId(), row.merchantId(),
                fromJson(row.offer(), Offer.class), row.status(), row.reason(), row.activityId(), row.needsOffline());
    }

    private String json(Object data) {
        try {
            return mapper.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("大促数据无法保存", e);
        }
    }

    private <T> T fromJson(String json, Class<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("大促数据无法读取", e);
        }
    }
}
