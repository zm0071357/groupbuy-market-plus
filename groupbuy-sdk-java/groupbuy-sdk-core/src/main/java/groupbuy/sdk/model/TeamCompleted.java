package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 已验签的成团履约清单，摘要来自原始字节。 */
@Getter
public final class TeamCompleted {
    private final String eventId;
    private final String mallId;
    private final String merchantId;
    private final Long activityId;
    private final String teamId;
    private final String payloadDigest;
    private final List<String> outTradeNos;
    private final String completionMode;
    private final Integer realPaidCount;
    private final Integer virtualFilledCount;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public TeamCompleted(
            @JsonProperty("eventId") String eventId,
            @JsonProperty("mallId") String mallId,
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("activityId") Long activityId,
            @JsonProperty("teamId") String teamId,
            @JsonProperty("payloadDigest") String payloadDigest,
            @JsonProperty("outTradeNos") List<String> outTradeNos,
            @JsonProperty("completionMode") String completionMode,
            @JsonProperty("realPaidCount") Integer realPaidCount,
            @JsonProperty("virtualFilledCount") Integer virtualFilledCount) {
        this.eventId = eventId;
        this.mallId = mallId;
        this.merchantId = merchantId;
        this.activityId = activityId;
        this.teamId = teamId;
        this.payloadDigest = payloadDigest;
        this.outTradeNos = outTradeNos == null ? null : Collections.unmodifiableList(new ArrayList<>(outTradeNos));
        this.completionMode = completionMode;
        this.realPaidCount = realPaidCount;
        this.virtualFilledCount = virtualFilledCount;
    }

}
