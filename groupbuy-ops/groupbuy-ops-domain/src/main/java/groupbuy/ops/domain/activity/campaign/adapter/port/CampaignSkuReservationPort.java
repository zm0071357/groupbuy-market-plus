package groupbuy.ops.domain.activity.campaign.adapter.port;

import java.time.Instant;

/** 向日常拼团提供已批准的大促 SKU 排期占用。 */
public interface CampaignSkuReservationPort {
    /** 判断同商城同店铺的 SKU 与目标时段是否存在已批准的大促排期。 */
    boolean hasReservation(String mallId, String merchantId, String skuId, Instant start, Instant end);
}
