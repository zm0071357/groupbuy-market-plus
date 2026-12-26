package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 原团免拼结果。 */
@Getter
public final class SkipResult {
    private final String teamId;
    private final Integer orderStatus;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public SkipResult(
            @JsonProperty("teamId") String teamId,
            @JsonProperty("orderStatus") Integer orderStatus) {
        this.teamId = teamId;
        this.orderStatus = orderStatus;
    }

}
