package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 标签目录，末页无后续游标。 */
@Getter
public final class TagPage {
    private final List<AudienceTag> items;
    private final String nextCursor;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public TagPage(
            @JsonProperty("items") List<AudienceTag> items,
            @JsonProperty("nextCursor") String nextCursor) {
        this.items = items == null ? null : Collections.unmodifiableList(new ArrayList<>(items));
        this.nextCursor = nextCursor;
    }

}
