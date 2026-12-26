package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 已验签的超时团，由商城逐单核对付款。 */
@Getter
public final class TeamTimeout {
    private final String eventId;
    private final String mallId;
    private final String merchantId;
    private final Long activityId;
    private final String teamId;
    private final String payloadDigest;
    private final List<String> outTradeNos;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public TeamTimeout(
            @JsonProperty("eventId") String eventId,
            @JsonProperty("mallId") String mallId,
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("activityId") Long activityId,
            @JsonProperty("teamId") String teamId,
            @JsonProperty("payloadDigest") String payloadDigest,
            @JsonProperty("outTradeNos") List<String> outTradeNos) {
        this.eventId = eventId;
        this.mallId = mallId;
        this.merchantId = merchantId;
        this.activityId = activityId;
        this.teamId = teamId;
        this.payloadDigest = payloadDigest;
        this.outTradeNos = outTradeNos == null ? null : Collections.unmodifiableList(new ArrayList<>(outTradeNos));
    }

}
