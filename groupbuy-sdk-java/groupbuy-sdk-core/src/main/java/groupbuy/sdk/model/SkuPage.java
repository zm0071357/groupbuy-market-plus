package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 可售商品及下一页游标。 */
@Getter
public final class SkuPage {
    private final List<Sku> items;
    private final String nextCursor;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public SkuPage(
            @JsonProperty("items") List<Sku> items,
            @JsonProperty("nextCursor") String nextCursor) {
        this.items = items == null ? null : Collections.unmodifiableList(new ArrayList<>(items));
        this.nextCursor = nextCursor;
    }

}
