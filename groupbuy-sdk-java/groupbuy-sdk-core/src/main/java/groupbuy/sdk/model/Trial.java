package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 商城活动价格、资格与在途组队。 */
@Getter
public final class Trial {
    private final Long activityId;
    private final Goods goods;
    private final List<Tier> tiers;
    private final CustomerEligibility customerEligibility;
    private final List<Team> teamList;
    private final Statistics statistics;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Trial(
            @JsonProperty("activityId") Long activityId,
            @JsonProperty("goods") Goods goods,
            @JsonProperty("tiers") List<Tier> tiers,
            @JsonProperty("customerEligibility") CustomerEligibility customerEligibility,
            @JsonProperty("teamList") List<Team> teamList,
            @JsonProperty("statistics") Statistics statistics) {
        this.activityId = activityId;
        this.goods = goods;
        this.tiers = tiers == null ? null : Collections.unmodifiableList(new ArrayList<>(tiers));
        this.customerEligibility = customerEligibility;
        this.teamList = teamList == null ? null : Collections.unmodifiableList(new ArrayList<>(teamList));
        this.statistics = statistics;
    }

}
