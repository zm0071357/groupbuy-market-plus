package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 按商城或店铺授权跳转。 */
@Getter
public final class LaunchRequest {
    private final String operatorId;
    private final String mallSessionId;
    private final String externalShopId;
    private final String scope;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public LaunchRequest(
            @JsonProperty("operatorId") String operatorId,
            @JsonProperty("mallSessionId") String mallSessionId,
            @JsonProperty("externalShopId") String externalShopId,
            @JsonProperty("scope") String scope) {
        this.operatorId = operatorId;
        this.mallSessionId = mallSessionId;
        this.externalShopId = externalShopId;
        this.scope = scope;
    }

    /** 单店工作区。 */
    public static LaunchRequest shop(String operator, String session, String shop) {
        return new LaunchRequest(operator, session, shop, null);
    }

    /** 商城运营工作区。 */
    public static LaunchRequest operations(String operator, String session) {
        return new LaunchRequest(operator, session, null, "MALL_OPERATIONS");
    }
}
