package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 单店实时授权。 */
@Getter
public final class ShopGrantQuery {
    private final String mallId;
    private final String externalShopId;
    private final String operatorId;
    private final String mallSessionId;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public ShopGrantQuery(
            @JsonProperty("mallId") String mallId,
            @JsonProperty("externalShopId") String externalShopId,
            @JsonProperty("operatorId") String operatorId,
            @JsonProperty("mallSessionId") String mallSessionId) {
        this.mallId = mallId;
        this.externalShopId = externalShopId;
        this.operatorId = operatorId;
        this.mallSessionId = mallSessionId;
    }

}
