package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 按商城原单退单。 */
@Getter
public final class RefundRequest {
    private final String merchantId;
    private final String userId;
    private final String outTradeNo;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public RefundRequest(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("userId") String userId,
            @JsonProperty("outTradeNo") String outTradeNo) {
        this.merchantId = merchantId;
        this.userId = userId;
        this.outTradeNo = outTradeNo;
    }

}
