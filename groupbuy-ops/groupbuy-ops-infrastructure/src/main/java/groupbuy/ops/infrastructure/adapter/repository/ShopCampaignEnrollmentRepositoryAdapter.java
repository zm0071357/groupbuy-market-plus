package groupbuy.ops.infrastructure.adapter.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ShopCampaignEnrollmentRepository;
import groupbuy.ops.infrastructure.dao.ShopCampaignEnrollmentDao;
import groupbuy.ops.infrastructure.dao.po.ShopCampaignEnrollmentPO;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.*;

/** 存取新版大促商品报名的报价快照、审核结果及执行状态。 */
@Repository
public class ShopCampaignEnrollmentRepositoryAdapter implements ShopCampaignEnrollmentRepository {
    private final ShopCampaignEnrollmentDao dao;
    private final ObjectMapper mapper;

    public ShopCampaignEnrollmentRepositoryAdapter(ShopCampaignEnrollmentDao dao, ObjectMapper mapper) {
        this.dao = dao;
        this.mapper = mapper;
    }

    @Override
    public Optional<Enrollment> findSku(String mallId, String merchantId, long campaignId, String skuId) {
        return Optional.ofNullable(dao.findSku(mallId, merchantId, campaignId, skuId)).map(this::fromRow);
    }

    @Override
    public Optional<Enrollment> find(String mallId, String merchantId, long campaignId, long id) {
        return Optional.ofNullable(dao.find(mallId, merchantId, campaignId, id)).map(this::fromRow);
    }

    @Override
    public Optional<Enrollment> findForUpdate(String mallId, String merchantId, long campaignId, long id) {
        return Optional.ofNullable(dao.findForUpdate(mallId, merchantId, campaignId, id)).map(this::fromRow);
    }

    @Override
    public List<Enrollment> list(String mallId, String merchantId, Long campaignId, String reviewType, int offset, int take) {
        return dao.list(mallId, merchantId, campaignId, reviewType, offset, take).stream().map(this::fromRow).toList();
    }

    @Override
    public List<CampaignCard> campaigns(String mallId, String merchantId, boolean available, Instant now, int offset, int take) {
        var campaigns = dao.campaigns(mallId, available, now, offset, take);
        Map<Long, Long> counts = counts(mallId, merchantId, campaigns.stream().map(row -> row.id()).toList());
        return campaigns.stream().map(row -> new CampaignCard(
                new CampaignModels.Campaign(row.id(), row.mallId(), new CampaignModels.Draft(
                        row.name(), row.description(), row.enrollStart(), row.enrollEnd(), row.startAt(), row.endAt(),
                        fromJson(row.rules(), CampaignModels.Rules.class)), row.status()),
                counts.getOrDefault(row.id(), 0L))).toList();
    }

    @Override
    public long countForCampaign(String mallId, String merchantId, long campaignId) {
        return counts(mallId, merchantId, List.of(campaignId)).getOrDefault(campaignId, 0L);
    }

    @Override
    public boolean hasOtherReservation(Enrollment row) {
        return dao.hasReservation(row.mallId(), row.merchantId(), row.skuId(), row.startAt(), row.endAt(), row.id());
    }

    @Override
    public boolean hasReservation(String mallId, String merchantId, String skuId, Instant start, Instant end) {
        return dao.hasReservation(mallId, merchantId, skuId, start, end, null);
    }

    @Override
    public void insert(Enrollment enrollment) {
        if (dao.insert(toRow(enrollment)) != 1) {
            throw new IllegalStateException("大促报名保存失败");
        }
    }

    @Override
    public boolean replace(Enrollment previous, Enrollment revised) {
        return dao.replace(previous.version(), toRow(revised)) == 1;
    }

    @Override
    public List<Enrollment> due(Instant now, int limit) {
        return dao.due(now, limit).stream().map(this::fromRow).toList();
    }

    private Map<Long, Long> counts(String mallId, String merchantId, List<Long> ids) {
        return ids.isEmpty() ? Map.of() : dao.counts(mallId, merchantId, ids).stream().collect(Collectors.toMap(
                ShopCampaignEnrollmentDao.CampaignCount::campaignId, ShopCampaignEnrollmentDao.CampaignCount::submittedSkus));
    }

    private Enrollment fromRow(ShopCampaignEnrollmentPO row) {
        return new Enrollment(row.getId(), row.getCampaignId(), row.getMallId(), row.getMerchantId(),
                row.getExternalShopId(), row.getShopName(), row.getSkuId(), row.getGoodsName(), row.getStartAt(),
                row.getEndAt(), row.getVersion(), Status.valueOf(row.getStatus()), ReviewStatus.valueOf(row.getReviewStatus()),
                fromJson(row.getApprovedOffer(), PriceSnapshot.class), fromJson(row.getPendingOffer(), PriceSnapshot.class),
                row.getReason(), row.getReviewReason(), row.getPublicationId(), row.getActivityId(), row.getNextAttemptAt(),
                row.getSubmittedAt(), row.getCampaignName());
    }

    private ShopCampaignEnrollmentPO toRow(Enrollment enrollment) {
        var row = new ShopCampaignEnrollmentPO();
        row.setId(enrollment.id());
        row.setCampaignId(enrollment.campaignId());
        row.setMallId(enrollment.mallId());
        row.setMerchantId(enrollment.merchantId());
        row.setExternalShopId(enrollment.externalShopId());
        row.setShopName(enrollment.shopName());
        row.setSkuId(enrollment.skuId());
        row.setGoodsName(enrollment.goodsName());
        row.setStartAt(enrollment.startAt());
        row.setEndAt(enrollment.endAt());
        row.setVersion(enrollment.version());
        row.setStatus(enrollment.status().name());
        row.setReviewStatus(enrollment.reviewStatus().name());
        row.setApprovedOffer(json(enrollment.approved()));
        row.setPendingOffer(json(enrollment.pending()));
        row.setReason(enrollment.reason());
        row.setReviewReason(enrollment.reviewReason());
        row.setPublicationId(enrollment.publicationId());
        row.setActivityId(enrollment.activityId());
        row.setNextAttemptAt(enrollment.nextAttemptAt());
        row.setSubmittedAt(enrollment.submittedAt());
        return row;
    }

    private String json(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("大促报名快照无法保存", failure);
        }
    }

    private <T> T fromJson(String value, Class<T> type) {
        if (value == null) {
            return null;
        }
        try {
            return mapper.readValue(value, type);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("大促报名快照无法读取", failure);
        }
    }
}
