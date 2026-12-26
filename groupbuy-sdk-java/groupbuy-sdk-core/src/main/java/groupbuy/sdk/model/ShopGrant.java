package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 单店授权与版本。 */
@Getter
public final class ShopGrant {
    private final String decision;
    private final String permission;
    private final String permissionVersion;
    private final String shopEligibility;
    private final String shopEligibilityVersion;
    private final String shopName;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public ShopGrant(
            @JsonProperty("decision") String decision,
            @JsonProperty("permission") String permission,
            @JsonProperty("permissionVersion") String permissionVersion,
            @JsonProperty("shopEligibility") String shopEligibility,
            @JsonProperty("shopEligibilityVersion") String shopEligibilityVersion,
            @JsonProperty("shopName") String shopName) {
        this.decision = decision;
        this.permission = permission;
        this.permissionVersion = permissionVersion;
        this.shopEligibility = shopEligibility;
        this.shopEligibilityVersion = shopEligibilityVersion;
        this.shopName = shopName;
    }

}
