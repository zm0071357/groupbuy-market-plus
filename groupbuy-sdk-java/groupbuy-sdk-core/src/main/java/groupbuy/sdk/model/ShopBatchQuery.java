package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 店铺批量查询。 */
@Getter
public final class ShopBatchQuery {
    private final String mallId;
    private final List<String> externalShopIds;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public ShopBatchQuery(
            @JsonProperty("mallId") String mallId,
            @JsonProperty("externalShopIds") List<String> externalShopIds) {
        this.mallId = mallId;
        this.externalShopIds = externalShopIds == null ? null : Collections.unmodifiableList(new ArrayList<>(externalShopIds));
    }

}
