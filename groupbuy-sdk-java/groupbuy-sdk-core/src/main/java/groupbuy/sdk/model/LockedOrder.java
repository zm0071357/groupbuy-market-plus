package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;
import java.time.Instant;

/** 锁单结果，金额为元，payPrice 为拼团商品价。 */
@Getter
public final class LockedOrder {
    private final String teamId;
    private final String orderId;
    private final BigDecimal originalPrice;
    private final BigDecimal deductionPrice;
    private final BigDecimal payPrice;
    private final Integer isHeader;
    private final Integer tradeOrderStatus;
    private final Instant payDeadline;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public LockedOrder(
            @JsonProperty("teamId") String teamId,
            @JsonProperty("orderId") String orderId,
            @JsonProperty("originalPrice") BigDecimal originalPrice,
            @JsonProperty("deductionPrice") BigDecimal deductionPrice,
            @JsonProperty("payPrice") BigDecimal payPrice,
            @JsonProperty("isHeader") Integer isHeader,
            @JsonProperty("tradeOrderStatus") Integer tradeOrderStatus,
            @JsonProperty("payDeadline") Instant payDeadline) {
        this.teamId = teamId;
        this.orderId = orderId;
        this.originalPrice = originalPrice;
        this.deductionPrice = deductionPrice;
        this.payPrice = payPrice;
        this.isHeader = isHeader;
        this.tradeOrderStatus = tradeOrderStatus;
        this.payDeadline = payDeadline;
    }

}
