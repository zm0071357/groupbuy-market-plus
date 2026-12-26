package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 开场前商品复核。 */
@Getter
public final class SkuVerifyQuery {
    private final String mallId;
    private final String externalShopId;
    private final List<String> skuIds;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public SkuVerifyQuery(
            @JsonProperty("mallId") String mallId,
            @JsonProperty("externalShopId") String externalShopId,
            @JsonProperty("skuIds") List<String> skuIds) {
        this.mallId = mallId;
        this.externalShopId = externalShopId;
        this.skuIds = skuIds == null ? null : Collections.unmodifiableList(new ArrayList<>(skuIds));
    }

}
