package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 商城维护的店铺与经营资格。 */
@Getter
public final class ShopInfo {
    private final String externalShopId;
    private final String shopName;
    private final String shopEligibility;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public ShopInfo(
            @JsonProperty("externalShopId") String externalShopId,
            @JsonProperty("shopName") String shopName,
            @JsonProperty("shopEligibility") String shopEligibility) {
        this.externalShopId = externalShopId;
        this.shopName = shopName;
        this.shopEligibility = shopEligibility;
    }

}
