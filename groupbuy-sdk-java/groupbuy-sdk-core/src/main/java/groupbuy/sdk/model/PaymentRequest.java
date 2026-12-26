package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.time.Instant;

/** 商城核实收款后上报原支付时点。 */
@Getter
public final class PaymentRequest {
    private final String merchantId;
    private final String userId;
    private final String outTradeNo;
    private final Instant outTradeNoPayTime;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public PaymentRequest(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("userId") String userId,
            @JsonProperty("outTradeNo") String outTradeNo,
            @JsonProperty("outTradeNoPayTime") Instant outTradeNoPayTime) {
        this.merchantId = merchantId;
        this.userId = userId;
        this.outTradeNo = outTradeNo;
        this.outTradeNoPayTime = outTradeNoPayTime;
    }

}
