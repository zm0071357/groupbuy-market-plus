package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 按店铺和商城单号补查。 */
@Getter
public final class OrderQuery {
    private final String merchantId;
    private final String outTradeNo;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public OrderQuery(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("outTradeNo") String outTradeNo) {
        this.merchantId = merchantId;
        this.outTradeNo = outTradeNo;
    }

}
