package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 当前商城的用户。 */
@Getter
public final class BalanceQuery {
    private final String userId;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public BalanceQuery(
            @JsonProperty("userId") String userId) {
        this.userId = userId;
    }

}
