package groupbuy.market.plus.cases;

import groupbuy.market.plus.domain.activity.model.entity.IndexTeamEntity;
import groupbuy.market.plus.domain.activity.model.entity.MarketProductEntity;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.StatisticsVO;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupBalanceVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;

import java.math.BigDecimal;
import java.util.List;

/** 商品页拼团试算用例。 */
public interface IIndexCaseService {

    /** 试算商品价格，返回当前用户可见的档位、组队、统计及参与资格。 */
    Result trial(MarketProductEntity product) throws Exception;

    /** 商品页需要的试算结果，免拼和老带新资格仅在相应玩法可见时返回。 */
    record Result(TrialBalanceEntity trial, List<GroupBuyTierVO> tiers, List<IndexTeamEntity> teams,
                  StatisticsVO statistics, long teamSnapshotTimeMillis, SkipGroup skipGroup,
                  CustomerEligibility customerEligibility) {
    }

    /** 免拼实付价（元）和用户在当前来源及渠道中的免拼余额。 */
    record SkipGroup(BigDecimal payPrice, SkipGroupBalanceVO balance) {
    }

    /** 开团和参团的业务拒绝原因，空值表示允许。 */
    record CustomerEligibility(ResponseCodeEnum openRejection, ResponseCodeEnum joinRejection) {
    }
}
