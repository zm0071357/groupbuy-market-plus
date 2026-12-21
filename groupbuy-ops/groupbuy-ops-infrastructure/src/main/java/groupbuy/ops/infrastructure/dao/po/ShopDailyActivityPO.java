package groupbuy.ops.infrastructure.dao.po;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

/** 对应单店日常活动排期及执行状态。 */
@Data
public class ShopDailyActivityPO {
    private String id;
    private String mallId;
    private String merchantId;
    private String externalShopId;
    private long version;
    private String status;
    private String skuId;
    private String goodsName;
    private BigDecimal originalPrice;
    private String specJson;
    private Instant startAt;
    private Instant endAt;
    private String publicationId;
    private String activityId;
    private String reason;
    private Instant nextAttemptAt;
}
