package groupbuy.ops.trigger.http;

import groupbuy.ops.api.workbench.dto.OperationsWorkbenchDTO.*;
import groupbuy.ops.domain.workbench.WorkbenchViews;

import java.util.function.Function;

/** 将工作台领域视图转换为页面需要的字段。 */
final class WorkbenchDtoAssembler {
    private WorkbenchDtoAssembler() {}

    static Daily daily(WorkbenchViews.Daily row) {
        var spec = row.settings();
        return new Daily(row.id(), row.merchantId(), row.shopName(), row.version(), row.status(), spec.skuId(),
                row.goodsName(), row.originalPrice(), spec.name(), spec.playType(), spec.startTime(), spec.endTime(),
                spec.validMinutes(), spec.userLimit(), spec.tiers().stream()
                    .map(tier -> new Tier(tier.targetCount(), tier.memberPrice(), tier.leaderPrice(), tier.minimumRealPaidCount())).toList(),
                spec.skipGroupPrice(), row.activityId(), row.reason());
    }

    static Home home(WorkbenchViews.Home row) {
        return new Home(row.attention().stream().map(WorkbenchDtoAssembler::daily).toList(),
                row.upcoming().stream().map(WorkbenchDtoAssembler::daily).toList(),
                row.active().stream().map(WorkbenchDtoAssembler::daily).toList());
    }

    static Shop shop(WorkbenchViews.Shop row) {
        return new Shop(row.merchantId(), row.externalShopId(), row.shopName(), row.shopEligibility(), row.activeActivities(), row.activeTeams());
    }

    static Campaign campaign(WorkbenchViews.Campaign row) {
        return new Campaign(row.id(), row.name(), row.status(), row.startTime(), row.endTime(), row.participatingShops(), row.activeSkus());
    }

    static Submission submission(WorkbenchViews.Submission row) {
        return new Submission(row.id(), row.merchantId(), row.shopName(), row.skuId(), row.status(), row.activityId(), row.reason());
    }

    static Order order(WorkbenchViews.Order row) {
        return new Order(row.outTradeNo(), row.merchantId(), row.shopName(), row.activityId(), row.activityName(),
                row.teamId(), row.payPrice(), row.lockedAt(), row.status(), row.teamStatus());
    }

    static TeamStatistics teamStatistics(WorkbenchViews.TeamStatistics row) {
        return new TeamStatistics(row.totalTeams(), row.completedTeams(), row.virtualCompletedTeams());
    }

    static Team team(WorkbenchViews.Team row) {
        return new Team(row.teamId(), row.merchantId(), row.shopName(), row.activityId(), row.activityName(),
                row.status(), row.targetCount(), row.completeCount(), row.startedAt(), row.endTime(),
                row.virtualCompleted(), row.virtualCompletedCount());
    }

    static <R,T> Page<T> page(WorkbenchViews.Page<R> rows, Function<R,T> map) {
        return new Page<>(rows.items().stream().map(map).toList(), rows.page(), rows.size(), rows.hasMore());
    }
}
