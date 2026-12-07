package groupbuy.ops.domain.campaign;

import java.math.BigDecimal;
import java.time.Instant;

/** 以商品报名编号调用核心的校验、发布及下架能力。 */
public interface CampaignProductPort {
    void preview(long submissionId, Product product);
    long publish(long submissionId, Product product);
    void offline(long submissionId);

    record Product(String mallId, String merchantId, String goodsId, String name, Instant startTime, Instant endTime,
                   Integer targetCount, BigDecimal memberPrice, Integer validMinutes) {}
}
