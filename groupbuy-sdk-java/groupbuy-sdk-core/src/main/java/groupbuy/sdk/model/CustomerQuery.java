package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 按接收进程绑定的商城读取用户。 */
@Getter
public final class CustomerQuery {
    private final String mallId;
    private final String userId;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public CustomerQuery(
            @JsonProperty("mallId") String mallId,
            @JsonProperty("userId") String userId) {
        this.mallId = mallId;
        this.userId = userId;
    }

}
