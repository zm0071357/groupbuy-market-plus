package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 商城店铺集合。 */
@Getter
public final class ShopBatch {
    private final List<ShopInfo> items;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public ShopBatch(
            @JsonProperty("items") List<ShopInfo> items) {
        this.items = items == null ? null : Collections.unmodifiableList(new ArrayList<>(items));
    }

}
