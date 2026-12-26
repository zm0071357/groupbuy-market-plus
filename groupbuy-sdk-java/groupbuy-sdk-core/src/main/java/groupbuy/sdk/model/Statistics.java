package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 活动累计统计。 */
@Getter
public final class Statistics {
    private final Integer allTeamCount;
    private final Integer allTeamCompleteCount;
    private final Integer allTeamUserCount;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Statistics(
            @JsonProperty("allTeamCount") Integer allTeamCount,
            @JsonProperty("allTeamCompleteCount") Integer allTeamCompleteCount,
            @JsonProperty("allTeamUserCount") Integer allTeamUserCount) {
        this.allTeamCount = allTeamCount;
        this.allTeamCompleteCount = allTeamCompleteCount;
        this.allTeamUserCount = allTeamUserCount;
    }

}
