package groupbuy.ops.domain.activity.campaign.adapter.port;

/** 判断一个商城店铺 SKU 是否已被平台终止本场大促售卖。 */
public interface CampaignSkuEnforcementPort {
    boolean isCampaignSkuTakenDown(String mallId, String merchantId, long campaignId, String skuId);
}
