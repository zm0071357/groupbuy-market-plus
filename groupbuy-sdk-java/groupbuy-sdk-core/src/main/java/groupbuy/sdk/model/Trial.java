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

    /** 仅用于关联试算与本次下单的诊断记录，不参与计价或幂等。 */
    private final String trialRequestId;

    /** 保持既有构造调用兼容。 */
    public Trial(Long activityId, Goods goods, List<Tier> tiers, CustomerEligibility customerEligibility, List<Team> teamList, Statistics statistics) {
        this(activityId, goods, tiers, customerEligibility, teamList, statistics, null);
    }

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Trial(
            @JsonProperty("activityId") Long activityId,
            @JsonProperty("goods") Goods goods,
            @JsonProperty("tiers") List<Tier> tiers,
            @JsonProperty("customerEligibility") CustomerEligibility customerEligibility,
            @JsonProperty("teamList") List<Team> teamList,
            @JsonProperty("statistics") Statistics statistics,
            @JsonProperty("trialRequestId") String trialRequestId) {
        this.trialRequestId = trialRequestId;
        this.activityId = activityId;
        this.goods = goods;
        this.tiers = tiers == null ? null : Collections.unmodifiableList(new ArrayList<>(tiers));
        this.customerEligibility = customerEligibility;
        this.teamList = teamList == null ? null : Collections.unmodifiableList(new ArrayList<>(teamList));
        this.statistics = statistics;
    }

}
