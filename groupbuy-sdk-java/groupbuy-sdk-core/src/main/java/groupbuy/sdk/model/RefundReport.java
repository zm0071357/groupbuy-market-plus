package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.time.Instant;

/** 确认整单退款或回应历史退款请求。 */
@Getter
public final class RefundReport {
    private final String merchantId;
    private final String outTradeNo;
    private final String refundRequestId;
    private final String status;
    private final String outRefundNo;
    private final Instant completedAt;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public RefundReport(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("outTradeNo") String outTradeNo,
            @JsonProperty("refundRequestId") String refundRequestId,
            @JsonProperty("status") String status,
            @JsonProperty("outRefundNo") String outRefundNo,
            @JsonProperty("completedAt") Instant completedAt) {
        this.merchantId = merchantId;
        this.outTradeNo = outTradeNo;
        this.refundRequestId = refundRequestId;
        this.status = status;
        this.outRefundNo = outRefundNo;
        this.completedAt = completedAt;
    }

    /** 整单退款成功后回报原渠道结果。 */
    public static RefundReport succeeded(String shop, String order, String refund, Instant time) {
        return new RefundReport(shop, order, null, "SUCCEEDED", refund, time);
    }

    /** 历史请求失败时必须携带原退款请求号。 */
    public static RefundReport legacyFailure(String shop, String order, String request) {
        return new RefundReport(shop, order, request, "FAILED", null, null);
    }
}
