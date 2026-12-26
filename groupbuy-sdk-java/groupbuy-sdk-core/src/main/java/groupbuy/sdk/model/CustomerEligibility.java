package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 用户当前的开团与参团资格。 */
@Getter
public final class CustomerEligibility {
    private final Boolean canOpen;
    private final Boolean canJoin;
    private final String openRejectCode;
    private final String joinRejectCode;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public CustomerEligibility(
            @JsonProperty("canOpen") Boolean canOpen,
            @JsonProperty("canJoin") Boolean canJoin,
            @JsonProperty("openRejectCode") String openRejectCode,
            @JsonProperty("joinRejectCode") String joinRejectCode) {
        this.canOpen = canOpen;
        this.canJoin = canJoin;
        this.openRejectCode = openRejectCode;
        this.joinRejectCode = joinRejectCode;
    }

}
