package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 由原团成员申请邀请码。 */
@Getter
public final class InviteRequest {
    private final String merchantId;
    private final String userId;
    private final String teamId;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public InviteRequest(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("userId") String userId,
            @JsonProperty("teamId") String teamId) {
        this.merchantId = merchantId;
        this.userId = userId;
        this.teamId = teamId;
    }

}
