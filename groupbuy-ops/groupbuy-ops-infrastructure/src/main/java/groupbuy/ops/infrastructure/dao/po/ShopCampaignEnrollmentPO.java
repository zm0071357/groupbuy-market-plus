package groupbuy.ops.infrastructure.dao.po;

import lombok.Data;

import java.time.Instant;

/** 对应新版大促 SKU 报名及两份价格快照。 */
@Data
public class ShopCampaignEnrollmentPO {
    private long id;
    private long campaignId;
    private String mallId;
    private String merchantId;
    private String externalShopId;
    private String shopName;
    private String skuId;
    private String goodsName;
    private Instant startAt;
    private Instant endAt;
    private long version;
    private String status;
    private String reviewStatus;
    private String approvedOffer;
    private String pendingOffer;
    private String reason;
    private String reviewReason;
    private String publicationId;
    private String activityId;
    private Instant nextAttemptAt;
    private Instant submittedAt;
    private String campaignName;
}
