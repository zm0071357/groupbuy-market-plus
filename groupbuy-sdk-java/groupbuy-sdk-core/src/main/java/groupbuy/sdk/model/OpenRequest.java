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

    /** 仅用于关联试算与本次下单的诊断记录，不参与计价或幂等。 */
    private final String trialRequestId;

    /** 保持既有构造调用兼容。 */
    public OpenRequest(String merchantId, String userId, String goodsId, Long activityId, String outTradeNo, Long tierId, String teamResultCallbackUrl) {
        this(merchantId, userId, goodsId, activityId, outTradeNo, tierId, teamResultCallbackUrl, null);
    }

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
            @JsonProperty("teamResultCallbackUrl") String teamResultCallbackUrl,
            @JsonProperty("trialRequestId") String trialRequestId) {
        this.trialRequestId = trialRequestId;
        this.merchantId = merchantId;
        this.userId = userId;
        this.goodsId = goodsId;
        this.activityId = activityId;
        this.outTradeNo = outTradeNo;
        this.tierId = tierId;
        this.teamResultCallbackUrl = teamResultCallbackUrl;
    }

}
