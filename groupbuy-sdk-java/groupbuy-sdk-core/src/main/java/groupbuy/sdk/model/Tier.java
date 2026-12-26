package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;

/** 商品档位，金额单位元。 */
@Getter
public final class Tier {
    private final Long tierId;
    private final Integer targetCount;
    private final BigDecimal memberPrice;
    private final BigDecimal leaderPrice;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Tier(
            @JsonProperty("tierId") Long tierId,
            @JsonProperty("targetCount") Integer targetCount,
            @JsonProperty("memberPrice") BigDecimal memberPrice,
            @JsonProperty("leaderPrice") BigDecimal leaderPrice) {
        this.tierId = tierId;
        this.targetCount = targetCount;
        this.memberPrice = memberPrice;
        this.leaderPrice = leaderPrice;
    }

}
