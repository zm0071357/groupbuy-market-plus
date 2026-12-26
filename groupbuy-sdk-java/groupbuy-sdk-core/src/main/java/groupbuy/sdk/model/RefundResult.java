package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 拼团侧退单结果，不证明资金到账。 */
@Getter
public final class RefundResult {
    private final String userId;
    private final String teamId;
    private final String orderId;
    private final String outTradeNo;
    private final String refundCode;
    private final String refundInfo;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public RefundResult(
            @JsonProperty("userId") String userId,
            @JsonProperty("teamId") String teamId,
            @JsonProperty("orderId") String orderId,
            @JsonProperty("outTradeNo") String outTradeNo,
            @JsonProperty("refundCode") String refundCode,
            @JsonProperty("refundInfo") String refundInfo) {
        this.userId = userId;
        this.teamId = teamId;
        this.orderId = orderId;
        this.outTradeNo = outTradeNo;
        this.refundCode = refundCode;
        this.refundInfo = refundInfo;
    }

}
