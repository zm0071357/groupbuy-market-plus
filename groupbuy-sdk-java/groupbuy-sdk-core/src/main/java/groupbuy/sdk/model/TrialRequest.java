package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 商品页试算。 */
@Getter
public final class TrialRequest {
    private final String merchantId;
    private final String userId;
    private final String goodsId;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public TrialRequest(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("userId") String userId,
            @JsonProperty("goodsId") String goodsId) {
        this.merchantId = merchantId;
        this.userId = userId;
        this.goodsId = goodsId;
    }

}
