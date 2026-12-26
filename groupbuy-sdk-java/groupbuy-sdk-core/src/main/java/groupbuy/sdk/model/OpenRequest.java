package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 开团，通知地址可由商城后端受控覆盖。 */
@Getter
public final class OpenRequest {
    private final String merchantId;
    private final String userId;
    private final String goodsId;
    private final Long activityId;
    private final String outTradeNo;
    private final Long tierId;
    private final String teamResultCallbackUrl;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public OpenRequest(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("userId") String userId,
            @JsonProperty("goodsId") String goodsId,
            @JsonProperty("activityId") Long activityId,
            @JsonProperty("outTradeNo") String outTradeNo,
            @JsonProperty("tierId") Long tierId,
            @JsonProperty("teamResultCallbackUrl") String teamResultCallbackUrl) {
        this.merchantId = merchantId;
        this.userId = userId;
        this.goodsId = goodsId;
        this.activityId = activityId;
        this.outTradeNo = outTradeNo;
        this.tierId = tierId;
        this.teamResultCallbackUrl = teamResultCallbackUrl;
    }

}
