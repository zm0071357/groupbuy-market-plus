package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 复核结果，资格变更时间必填。 */
@Getter
public final class SkuVerification {
    private final String shopEligibility;
    private final Instant shopEligibilityChangedAt;
    private final List<Sku> items;
    private final List<String> allowedPlayTypes;
    private final BigDecimal minimumDiscountRatio;
    private final BigDecimal maximumDiscountAmount;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public SkuVerification(
            @JsonProperty("shopEligibility") String shopEligibility,
            @JsonProperty("shopEligibilityChangedAt") Instant shopEligibilityChangedAt,
            @JsonProperty("items") List<Sku> items,
            @JsonProperty("allowedPlayTypes") List<String> allowedPlayTypes,
            @JsonProperty("minimumDiscountRatio") BigDecimal minimumDiscountRatio,
            @JsonProperty("maximumDiscountAmount") BigDecimal maximumDiscountAmount) {
        this.shopEligibility = shopEligibility;
        this.shopEligibilityChangedAt = shopEligibilityChangedAt;
        this.items = items == null ? null : Collections.unmodifiableList(new ArrayList<>(items));
        this.allowedPlayTypes = allowedPlayTypes == null ? null : Collections.unmodifiableList(new ArrayList<>(allowedPlayTypes));
        this.minimumDiscountRatio = minimumDiscountRatio;
        this.maximumDiscountAmount = maximumDiscountAmount;
    }

}
