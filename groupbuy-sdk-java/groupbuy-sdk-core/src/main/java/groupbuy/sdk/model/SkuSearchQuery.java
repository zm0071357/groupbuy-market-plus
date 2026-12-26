package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 可售商品查询。 */
@Getter
public final class SkuSearchQuery {
    private final String mallId;
    private final String externalShopId;
    private final String keyword;
    private final String cursor;
    private final Integer limit;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public SkuSearchQuery(
            @JsonProperty("mallId") String mallId,
            @JsonProperty("externalShopId") String externalShopId,
            @JsonProperty("keyword") String keyword,
            @JsonProperty("cursor") String cursor,
            @JsonProperty("limit") Integer limit) {
        this.mallId = mallId;
        this.externalShopId = externalShopId;
        this.keyword = keyword;
        this.cursor = cursor;
        this.limit = limit;
    }

}
