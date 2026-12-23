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
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupBalanceVO;
import groupbuy.market.plus.domain.trade.service.lock.CustomerEligibilityService;
import groupbuy.market.plus.domain.trade.service.lock.CustomerEligibilityService.Assessment;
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

        ActivityOwnerVO owner = product.getOwner();
        // 商城商品先由试算解析归属，后续组队查询使用中台商品号。
        String internalGoodsId = owner.isLegacy() ? product.getGoodsId() : trial.getGoodsId();
        List<IndexTeamEntity> teams = indexGroupBuyMarketService.getTeamList(activity.getActivityId(),
                product.getUserId(), internalGoodsId, product.getSource(), product.getChannel(), 1, 2, owner);
        if (teams == null) {
            teams = List.of();
        }
        StatisticsVO statistics = indexGroupBuyMarketService.getStatistics(activity.getActivityId(), internalGoodsId, owner);
        long teamSnapshotTimeMillis = System.currentTimeMillis();

        // 同一次试算的活动和在途组队共享一份实时资料。
        var requiredTagIds = activity.getRequiredAudienceTagIds();
        boolean audienceRestricted = !requiredTagIds.isEmpty();
        CustomerRuleVO openingRule = eligible && oldBringsNewEnabled
                ? customerEligibilityService.openingRule(owner, activity.getCustomerRule()) : null;
        Assessment assessment = eligible && (audienceRestricted || oldBringsNewEnabled
                || teams.stream().anyMatch(team -> team.getCustomerRule() != null))
                ? customerEligibilityService.assess(owner, product.getUserId()) : null;
        ResponseCodeEnum audienceRejection = assessment == null ? null
                : assessment.audienceRejection(requiredTagIds, activity.getAudienceTagMatchMode());
        List<GroupBuyTierVO> tiers = eligible && canOpen && audienceRejection == null
                ? GroupBuyTierVO.validate(activity.getTiers(), trial.getOriginalPrice()) : List.of();

        SkipGroup skipGroup = null;
        if ((owner.isLegacy() || activity.isCampaignSkipOnly()) && eligible && canOpen && !oldBringsNewEnabled
                && audienceRejection == null && GroupBuyPrice.isValidOffer(activity.getSkipGroupPrice(), trial.getOriginalPrice())) {
            SkipGroupBalanceVO balance = owner.isLegacy()
                    ? lockOrderService.getSkipGroupBalance(product.getUserId(), product.getSource(), product.getChannel())
                    : lockOrderService.getSkipGroupBalance(owner, product.getUserId(), product.getSource(), product.getChannel());
            skipGroup = new SkipGroup(activity.getSkipGroupPrice(), balance);
        }
        CustomerEligibility customerEligibility = null;
        if (audienceRejection != null) {
            customerEligibility = new CustomerEligibility(audienceRejection, audienceRejection);
        } else if (oldBringsNewEnabled) {
            customerEligibility = customerEligibility(openingRule, assessment, canOpen);
        } else if (audienceRestricted) {
            ResponseCodeEnum rejection = !eligible ? ResponseCodeEnum.E0033 : canOpen ? null : ResponseCodeEnum.E0038;
            customerEligibility = new CustomerEligibility(rejection, rejection);
        }

        var visibleTeams = teams.stream()
                .map(team -> visibleTeam(team, eligible, canOpen, teamSnapshotTimeMillis, assessment, audienceRestricted, audienceRejection))
                .toList();
        return new Result(trial, tiers, visibleTeams, statistics, teamSnapshotTimeMillis, skipGroup, customerEligibility);
    }

    private IndexTeamEntity visibleTeam(IndexTeamEntity team, boolean eligible, boolean activityOpen,
                                        long teamSnapshotTimeMillis, Assessment assessment, boolean audienceRestricted,
                                        ResponseCodeEnum audienceRejection) {
        // 资格未通过时保留组队进度。
        IndexTeamEntity.IndexTeamEntityBuilder view = eligible && audienceRejection == null
                ? team.toBuilder() : IndexTeamEntity.builder()
                .teamId(team.getTeamId())
                .targetCount(team.getTargetCount())
                .completeCount(team.getCompleteCount())
                .lockCount(team.getLockCount())
                .startTime(team.getStartTime())
                .endTime(team.getEndTime());
        if (team.getCustomerRule() != null || audienceRestricted) {
            ResponseCodeEnum rejection = audienceRejection == null
                    ? joinRejection(team, eligible, activityOpen, teamSnapshotTimeMillis, assessment) : audienceRejection;
            view.canJoin(rejection == null).joinRejection(rejection);
        }
        return view.build();
    }

    private ResponseCodeEnum joinRejection(IndexTeamEntity team, boolean eligible, boolean activityOpen,
                                           long teamSnapshotTimeMillis, Assessment assessment) {
        if (!eligible) {
            return ResponseCodeEnum.E0033;
        }
        if (!activityOpen) {
            return ResponseCodeEnum.E0038;
        }
        if (team.getEndTime() != null && team.getEndTime().getTime() <= teamSnapshotTimeMillis) {
            return ResponseCodeEnum.E0029;
        }
        if (team.getLockCount() != null && team.getTargetCount() != null && team.getLockCount() >= team.getTargetCount()) {
            return ResponseCodeEnum.E0012;
        }
        if (team.isAlreadyJoined()) {
            return ResponseCodeEnum.E0009;
        }
        return team.getCustomerRule() == null ? null : assessment.qualify(team.getCustomerRule()).rejection(true);
    }

    private CustomerEligibility customerEligibility(CustomerRuleVO openingRule, Assessment assessment, boolean canOpen) {
        if (assessment == null) {
            return new CustomerEligibility(ResponseCodeEnum.E0033, ResponseCodeEnum.E0033);
        }
        CustomerEligibilityService.Qualification qualification = assessment.qualify(openingRule);
        return new CustomerEligibility(canOpen ? qualification.rejection(false) : ResponseCodeEnum.E0038,
                qualification.rejection(true));
    }
}
