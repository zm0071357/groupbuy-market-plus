package groupbuy.market.plus.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 店铺日常拼团与大促固定最终价的运营服务内网协议。 */
public final class ShopDailyActivityDTO {
    private ShopDailyActivityDTO() {}

    /** 生效报价。时间是 UTC 时间点，金额单位为元。 */
    public record Publication(String mallId, String merchantId, String skuId, String goodsName,
                              BigDecimal originalPrice, String name, String playType, Instant startTime,
                              Instant endTime, Integer validMinutes, Integer userLimit, List<Tier> tiers,
                              BigDecimal skipGroupPrice) {}

    /** 档位人数、团员最终价和可选团长最终价。 */
    public record Tier(Integer targetCount, BigDecimal memberPrice, BigDecimal leaderPrice) {}

    /** 核心活动编号由字符串传递，避免调用方精度丢失。 */
    public record Published(String activityId) {}

    /** 活动销售时段是否与同一 SKU 已有活动相交。 */
    public record Conflict(boolean conflict) {}

    /** 结束请求只允许操作指定商城与店铺归属。 */
    public record Owner(String mallId, String merchantId) {}
}
