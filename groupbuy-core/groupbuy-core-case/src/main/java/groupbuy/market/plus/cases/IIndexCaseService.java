package groupbuy.market.plus.cases;

import groupbuy.market.plus.domain.activity.model.entity.IndexTeamEntity;
import groupbuy.market.plus.domain.activity.model.entity.MarketProductEntity;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.StatisticsVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;

import java.util.List;

/** 商品页拼团试算用例。 */
public interface IIndexCaseService {

    /** 试算商品价格，返回当前用户可见的档位、组队、统计及参与资格。 */
    Result trial(MarketProductEntity product) throws Exception;

    /** 商品页需要的试算结果及当前用户参与资格。 */
    record Result(TrialBalanceEntity trial, List<GroupBuyTierVO> tiers, List<IndexTeamEntity> teams,
                  StatisticsVO statistics, long teamSnapshotTimeMillis,
                  CustomerEligibility customerEligibility) {
    }

    /** 开团和参团的业务拒绝原因，空值表示允许。 */
    record CustomerEligibility(ResponseCodeEnum openRejection, ResponseCodeEnum joinRejection) {
    }
}
