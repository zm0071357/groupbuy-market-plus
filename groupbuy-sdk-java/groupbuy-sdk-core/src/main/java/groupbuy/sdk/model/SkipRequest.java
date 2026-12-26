package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 原团团长使用免拼机会。 */
@Getter
public final class SkipRequest {
    private final String merchantId;
    private final String userId;
    private final String outTradeNo;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public SkipRequest(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("userId") String userId,
            @JsonProperty("outTradeNo") String outTradeNo) {
        this.merchantId = merchantId;
        this.userId = userId;
        this.outTradeNo = outTradeNo;
    }

}
