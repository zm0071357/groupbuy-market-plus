package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 按店铺查看组队。 */
@Getter
public final class TeamQuery {
    private final String merchantId;
    private final String teamId;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public TeamQuery(
            @JsonProperty("merchantId") String merchantId,
            @JsonProperty("teamId") String teamId) {
        this.merchantId = merchantId;
        this.teamId = teamId;
    }

}
