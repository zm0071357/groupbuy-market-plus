package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.time.Instant;

/** 本次促成成团与组队当前状态分别返回。 */
@Getter
public final class PaymentResult {
    private final String userId;
    private final String teamId;
    private final Long activityId;
    private final String outTradeNo;
    private final Instant outTradeNoPayTime;
    private final Boolean isComplete;
    private final Integer orderStatus;
    private final Integer teamStatus;
    private final Boolean refundRequired;
    private final String source;
    private final String channel;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public PaymentResult(
            @JsonProperty("userId") String userId,
            @JsonProperty("teamId") String teamId,
            @JsonProperty("activityId") Long activityId,
            @JsonProperty("outTradeNo") String outTradeNo,
            @JsonProperty("outTradeNoPayTime") Instant outTradeNoPayTime,
            @JsonProperty("isComplete") Boolean isComplete,
            @JsonProperty("orderStatus") Integer orderStatus,
            @JsonProperty("teamStatus") Integer teamStatus,
            @JsonProperty("refundRequired") Boolean refundRequired,
            @JsonProperty("source") String source,
            @JsonProperty("channel") String channel) {
        this.userId = userId;
        this.teamId = teamId;
        this.activityId = activityId;
        this.outTradeNo = outTradeNo;
        this.outTradeNoPayTime = outTradeNoPayTime;
        this.isComplete = isComplete;
        this.orderStatus = orderStatus;
        this.teamStatus = teamStatus;
        this.refundRequired = refundRequired;
        this.source = source;
        this.channel = channel;
    }

}
