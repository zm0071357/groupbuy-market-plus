package groupbuy.market.plus.cases.activity;

import groupbuy.market.plus.cases.IIndexCaseService;
import groupbuy.market.plus.domain.activity.model.entity.IndexTeamEntity;
import groupbuy.market.plus.domain.activity.model.entity.MarketProductEntity;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyPrice;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.StatisticsVO;
import groupbuy.market.plus.domain.activity.service.IndexGroupBuyMarketService;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupBalanceVO;
import groupbuy.market.plus.domain.trade.service.lock.CustomerEligibilityService;
import groupbuy.market.plus.domain.trade.service.lock.LockOrderService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Date;
import java.util.List;

/** 聚合活动试算、组队信息和用户参与资格。 */
@Service
public class IndexCaseService implements IIndexCaseService {

    @Resource
    private IndexGroupBuyMarketService indexGroupBuyMarketService;

    @Resource
    private LockOrderService lockOrderService;

    @Resource
    private CustomerEligibilityService customerEligibilityService;

    /** 按商品归属试算，并保留当前用户可见的拼团数据。 */
    @Override
    public Result trial(MarketProductEntity product) throws Exception {
        TrialBalanceEntity trial = indexGroupBuyMarketService.indexMarketTrial(product);
        ActivityVO activity = trial.getActivityVO();
        boolean eligible = Boolean.TRUE.equals(trial.getIsEnable());
        Date now = new Date();
        boolean canOpen = activity.getOpeningEnabled() == null || (activity.getOpeningEnabled()
                && !now.before(activity.getStartTime()) && now.before(activity.getEndTime()));
        boolean oldBringsNewEnabled = activity.getEligibilityShopId() != null;

        List<GroupBuyTierVO> tiers = eligible && canOpen
                ? GroupBuyTierVO.validate(activity.getTiers(), trial.getOriginalPrice())
                : List.of();

        ActivityOwnerVO owner = product.getOwner();
        // 商城商品先由试算解析归属，后续组队查询使用中台商品号。
        String internalGoodsId = owner.isLegacy() ? product.getGoodsId() : trial.getGoodsId();
        List<IndexTeamEntity> teams = indexGroupBuyMarketService.getTeamList(activity.getActivityId(),
                product.getUserId(), internalGoodsId, product.getSource(), product.getChannel(), 1, 2, owner);
        StatisticsVO statistics = indexGroupBuyMarketService.getStatistics(activity.getActivityId(), internalGoodsId, owner);
        long teamSnapshotTimeMillis = System.currentTimeMillis();

        SkipGroup skipGroup = null;
        if ((owner.isLegacy() || activity.isCampaignSkipOnly()) && eligible && canOpen && !oldBringsNewEnabled
                && GroupBuyPrice.isValidOffer(activity.getSkipGroupPrice(), trial.getOriginalPrice())) {
            SkipGroupBalanceVO balance = owner.isLegacy()
                    ? lockOrderService.getSkipGroupBalance(product.getUserId(), product.getSource(), product.getChannel())
                    : lockOrderService.getSkipGroupBalance(owner, product.getUserId(), product.getSource(), product.getChannel());
            skipGroup = new SkipGroup(activity.getSkipGroupPrice(), balance);
        }
        CustomerEligibility customerEligibility = oldBringsNewEnabled
                ? customerEligibility(owner, product.getUserId(), eligible, canOpen)
                : null;

        return new Result(trial, tiers, visibleTeams(teams, eligible), statistics, teamSnapshotTimeMillis,
                skipGroup, customerEligibility);
    }

    private List<IndexTeamEntity> visibleTeams(List<IndexTeamEntity> teams, boolean eligible) {
        if (teams == null || teams.isEmpty()) {
            return List.of();
        }
        if (eligible) {
            return teams;
        }
        // 未命中优惠的用户仍可查看组队进度，但不能看到档位和团员价。
        return teams.stream()
                .map(team -> IndexTeamEntity.builder()
                        .teamId(team.getTeamId())
                        .targetCount(team.getTargetCount())
                        .completeCount(team.getCompleteCount())
                        .lockCount(team.getLockCount())
                        .startTime(team.getStartTime())
                        .endTime(team.getEndTime())
                        .build())
                .toList();
    }

    private CustomerEligibility customerEligibility(ActivityOwnerVO owner, String userId, boolean eligible, boolean canOpen) {
        if (!eligible) {
            return new CustomerEligibility(ResponseCodeEnum.E0033, ResponseCodeEnum.E0033);
        }
        CustomerEligibilityService.Qualification qualification = customerEligibilityService.qualify(owner, userId);
        return new CustomerEligibility(canOpen ? qualification.rejection(false) : ResponseCodeEnum.E0038,
                qualification.rejection(true));
    }
}
