package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 已验签的虚拟成团余单处理指令。 */
@Getter
public final class OrderCloseRequired {
    private final String eventId;
    private final String mallId;
    private final String merchantId;
    private final Long activityId;
    private final String teamId;
    private final String payloadDigest;
    private final String orderId;
    private final String outTradeNo;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public OrderCloseRequired(
            @JsonProperty("eventId") String eventId,
            @JsonProperty("mallId") String mallId,
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("activityId") Long activityId,
            @JsonProperty("teamId") String teamId,
            @JsonProperty("payloadDigest") String payloadDigest,
            @JsonProperty("orderId") String orderId,
            @JsonProperty("outTradeNo") String outTradeNo) {
        this.eventId = eventId;
        this.mallId = mallId;
        this.merchantId = merchantId;
        this.activityId = activityId;
        this.teamId = teamId;
        this.payloadDigest = payloadDigest;
        this.orderId = orderId;
        this.outTradeNo = outTradeNo;
    }

}
