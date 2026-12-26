package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 商城运营实时授权。 */
@Getter
public final class OperationsGrantQuery {
    private final String mallId;
    private final String operatorId;
    private final String mallSessionId;
    private final String scope;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public OperationsGrantQuery(
            @JsonProperty("mallId") String mallId,
            @JsonProperty("operatorId") String operatorId,
            @JsonProperty("mallSessionId") String mallSessionId,
            @JsonProperty("scope") String scope) {
        this.mallId = mallId;
        this.operatorId = operatorId;
        this.mallSessionId = mallSessionId;
        this.scope = scope;
    }

}
