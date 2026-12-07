package groupbuy.market.plus.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** 运营服务将审核通过的大促商品转成普通拼团所使用的接口对象。 */
public final class CampaignProductDTO {
    private CampaignProductDTO() {}

    /** 商品按商城和店铺归属，时间须带时区，价格以元计，单团有效期以分钟计。 */
    public record Product(String mallId, String merchantId, String goodsId, String name, Instant startTime,
                          Instant endTime, Integer targetCount, BigDecimal memberPrice, Integer validMinutes) {}

    /** 已发布的核心活动编号，使用同一个报名编号重试时保持稳定。 */
    public record Published(long activityId) {}
}
