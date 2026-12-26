package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 付款后免拼机会与累计进度。 */
@Getter
public final class SkipBalance {
    private final Boolean enabled;
    private final Integer threshold;
    private final Long available;
    private final Long ordersUntilNext;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public SkipBalance(
            @JsonProperty("enabled") Boolean enabled,
            @JsonProperty("threshold") Integer threshold,
            @JsonProperty("available") Long available,
            @JsonProperty("ordersUntilNext") Long ordersUntilNext) {
        this.enabled = enabled;
        this.threshold = threshold;
        this.available = available;
        this.ordersUntilNext = ordersUntilNext;
    }

}
