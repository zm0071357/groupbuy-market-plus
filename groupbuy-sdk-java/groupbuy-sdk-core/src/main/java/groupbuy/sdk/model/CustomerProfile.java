package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 未提供与零笔、未命中标签严格区分。 */
@Getter
public final class CustomerProfile {
    private final Instant accountCreatedAt;
    private final Long completedOrderCount;
    private final List<String> audienceTagIds;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public CustomerProfile(
            @JsonProperty("accountCreatedAt") Instant accountCreatedAt,
            @JsonProperty("completedOrderCount") Long completedOrderCount,
            @JsonProperty("audienceTagIds") List<String> audienceTagIds) {
        this.accountCreatedAt = accountCreatedAt;
        this.completedOrderCount = completedOrderCount;
        this.audienceTagIds = audienceTagIds == null ? null : Collections.unmodifiableList(new ArrayList<>(audienceTagIds));
    }

}
