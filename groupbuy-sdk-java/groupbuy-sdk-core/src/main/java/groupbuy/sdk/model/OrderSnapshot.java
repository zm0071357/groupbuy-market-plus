package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;
import java.time.Instant;

/** 订单与退款状态，金额单位为元。 */
@Getter
public final class OrderSnapshot {
    private final String outTradeNo;
    private final String orderId;
    private final String teamId;
    private final Long activityId;
    private final Integer orderStatus;
    private final Integer teamStatus;
    private final BigDecimal payPrice;
    private final Instant payDeadline;
    private final String refundStatus;
    private final String outRefundNo;
    private final Instant refundCompletedAt;
    private final BigDecimal reportedPaidAmount;
    private final Instant reportedPaidAt;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public OrderSnapshot(
            @JsonProperty("outTradeNo") String outTradeNo,
            @JsonProperty("orderId") String orderId,
            @JsonProperty("teamId") String teamId,
            @JsonProperty("activityId") Long activityId,
            @JsonProperty("orderStatus") Integer orderStatus,
            @JsonProperty("teamStatus") Integer teamStatus,
            @JsonProperty("payPrice") BigDecimal payPrice,
            @JsonProperty("payDeadline") Instant payDeadline,
            @JsonProperty("refundStatus") String refundStatus,
            @JsonProperty("outRefundNo") String outRefundNo,
            @JsonProperty("refundCompletedAt") Instant refundCompletedAt,
            @JsonProperty("reportedPaidAmount") BigDecimal reportedPaidAmount,
            @JsonProperty("reportedPaidAt") Instant reportedPaidAt) {
        this.outTradeNo = outTradeNo;
        this.orderId = orderId;
        this.teamId = teamId;
        this.activityId = activityId;
        this.orderStatus = orderStatus;
        this.teamStatus = teamStatus;
        this.payPrice = payPrice;
        this.payDeadline = payDeadline;
        this.refundStatus = refundStatus;
        this.outRefundNo = outRefundNo;
        this.refundCompletedAt = refundCompletedAt;
        this.reportedPaidAmount = reportedPaidAmount;
        this.reportedPaidAt = reportedPaidAt;
    }

}
