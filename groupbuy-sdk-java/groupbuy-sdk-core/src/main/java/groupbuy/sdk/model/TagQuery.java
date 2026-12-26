package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 可选关键词、游标和页大小。 */
@Getter
public final class TagQuery {
    private final String keyword;
    private final String cursor;
    private final Integer limit;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public TagQuery(
            @JsonProperty("keyword") String keyword,
            @JsonProperty("cursor") String cursor,
            @JsonProperty("limit") Integer limit) {
        this.keyword = keyword;
        this.cursor = cursor;
        this.limit = limit;
    }

}
