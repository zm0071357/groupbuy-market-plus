package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.time.Instant;

/** 邀请人与邀请码的有效期。 */
@Getter
public final class Invite {
    private final String inviteUserId;
    private final String teamId;
    private final String inviteId;
    private final Instant startTime;
    private final Instant endTime;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Invite(
            @JsonProperty("inviteUserId") String inviteUserId,
            @JsonProperty("teamId") String teamId,
            @JsonProperty("inviteId") String inviteId,
            @JsonProperty("startTime") Instant startTime,
            @JsonProperty("endTime") Instant endTime) {
        this.inviteUserId = inviteUserId;
        this.teamId = teamId;
        this.inviteId = inviteId;
        this.startTime = startTime;
        this.endTime = endTime;
    }

}
