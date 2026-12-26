package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.time.Instant;

/** 当前组队进度。 */
@Getter
public final class TeamProgress {
    private final Instant endTime;
    private final Integer status;
    private final Integer targetCount;
    private final Integer completeCount;
    private final Integer lockCount;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public TeamProgress(
            @JsonProperty("endTime") Instant endTime,
            @JsonProperty("status") Integer status,
            @JsonProperty("targetCount") Integer targetCount,
            @JsonProperty("completeCount") Integer completeCount,
            @JsonProperty("lockCount") Integer lockCount) {
        this.endTime = endTime;
        this.status = status;
        this.targetCount = targetCount;
        this.completeCount = completeCount;
        this.lockCount = lockCount;
    }

}
