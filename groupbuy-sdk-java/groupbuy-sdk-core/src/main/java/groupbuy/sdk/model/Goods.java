package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;

/** 试算商品，金额单位元。 */
@Getter
public final class Goods {
    private final String goodsId;
    private final BigDecimal originalPrice;
    private final BigDecimal deductionPrice;
    private final BigDecimal payPrice;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Goods(
            @JsonProperty("goodsId") String goodsId,
            @JsonProperty("originalPrice") BigDecimal originalPrice,
            @JsonProperty("deductionPrice") BigDecimal deductionPrice,
            @JsonProperty("payPrice") BigDecimal payPrice) {
        this.goodsId = goodsId;
        this.originalPrice = originalPrice;
        this.deductionPrice = deductionPrice;
        this.payPrice = payPrice;
    }

}
