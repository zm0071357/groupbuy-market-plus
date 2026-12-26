package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;
import java.time.Instant;

/** 可展示组队与参团条件。 */
@Getter
public final class Team {
    private final Long tierId;
    private final BigDecimal memberPrice;
    private final String teamId;
    private final Integer targetCount;
    private final Integer completeCount;
    private final Integer lockCount;
    private final Instant startTime;
    private final Instant endTime;
    private final String validTimeCountdown;
    private final Boolean canJoin;
    private final String joinRejectCode;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Team(
            @JsonProperty("tierId") Long tierId,
            @JsonProperty("memberPrice") BigDecimal memberPrice,
            @JsonProperty("teamId") String teamId,
            @JsonProperty("targetCount") Integer targetCount,
            @JsonProperty("completeCount") Integer completeCount,
            @JsonProperty("lockCount") Integer lockCount,
            @JsonProperty("startTime") Instant startTime,
            @JsonProperty("endTime") Instant endTime,
            @JsonProperty("validTimeCountdown") String validTimeCountdown,
            @JsonProperty("canJoin") Boolean canJoin,
            @JsonProperty("joinRejectCode") String joinRejectCode) {
        this.tierId = tierId;
        this.memberPrice = memberPrice;
        this.teamId = teamId;
        this.targetCount = targetCount;
        this.completeCount = completeCount;
        this.lockCount = lockCount;
        this.startTime = startTime;
        this.endTime = endTime;
        this.validTimeCountdown = validTimeCountdown;
        this.canJoin = canJoin;
        this.joinRejectCode = joinRejectCode;
    }

}
