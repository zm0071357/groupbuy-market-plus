package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;

/** 本店商品，原价单位元。 */
@Getter
public final class Sku {
    private final String skuId;
    private final String name;
    private final String specification;
    private final String imageUrl;
    private final BigDecimal originalPrice;
    private final String status;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Sku(
            @JsonProperty("skuId") String skuId,
            @JsonProperty("name") String name,
            @JsonProperty("specification") String specification,
            @JsonProperty("imageUrl") String imageUrl,
            @JsonProperty("originalPrice") BigDecimal originalPrice,
            @JsonProperty("status") String status) {
        this.skuId = skuId;
        this.name = name;
        this.specification = specification;
        this.imageUrl = imageUrl;
        this.originalPrice = originalPrice;
        this.status = status;
    }

}
