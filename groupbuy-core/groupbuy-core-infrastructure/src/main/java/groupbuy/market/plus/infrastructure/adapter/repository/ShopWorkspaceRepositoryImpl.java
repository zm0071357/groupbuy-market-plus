package groupbuy.market.plus.infrastructure.adapter.repository;

import groupbuy.market.plus.domain.activity.adapter.repository.ShopWorkspaceRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopWorkspaceVO;
import groupbuy.market.plus.domain.trade.model.valobj.ActivityStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamCompletionStatisticsVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.infrastructure.dao.ShopWorkspaceDao;
import groupbuy.market.plus.infrastructure.dao.po.ShopWorkspaceRows;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 把工作区所需的最小行数据转换为拼团领域视图。 */
@Repository
public class ShopWorkspaceRepositoryImpl implements ShopWorkspaceRepository {
    private final ShopWorkspaceDao dao;

    public ShopWorkspaceRepositoryImpl(ShopWorkspaceDao dao) {
        this.dao = dao;
    }

    @Override
    public List<ShopWorkspaceVO.ActivityRecord> activities(ActivityOwnerVO owner, ShopWorkspaceVO.PageRequest page) {
        return dao.activities(owner, page.offset(), page.fetchSize()).stream().map(ShopWorkspaceRepositoryImpl::activity).toList();
    }

    @Override
    public ShopWorkspaceVO.ActivityRecord activity(ActivityOwnerVO owner, long activityId) {
        var row = dao.activity(owner, activityId);
        return row == null ? null : activity(row);
    }

    @Override
    public Map<Long, List<String>> products(ActivityOwnerVO owner, List<Long> activityIds) {
        if (activityIds.isEmpty()) return Map.of();
        return dao.products(owner, activityIds).stream().collect(Collectors.groupingBy(
                ShopWorkspaceRows.Product::getActivityId,
                Collectors.mapping(ShopWorkspaceRows.Product::getGoodsName, Collectors.toUnmodifiableList())));
    }

    @Override
    public List<ShopWorkspaceVO.Team> teams(ActivityOwnerVO owner, long activityId, ShopWorkspaceVO.PageRequest page) {
        return dao.teams(owner, activityId, page.offset(), page.fetchSize()).stream()
                .map(ShopWorkspaceRepositoryImpl::team).toList();
    }

    @Override
    public TeamCompletionStatisticsVO teamStatistics(ActivityOwnerVO owner, long activityId) {
        var row = dao.teamStatistics(owner, activityId);
        return new TeamCompletionStatisticsVO(row.getTotalTeams(), row.getCompletedTeams(), row.getVirtualCompletedTeams());
    }

    @Override
    public ShopWorkspaceVO.Team team(ActivityOwnerVO owner, long activityId, String teamId) {
        var row = dao.team(owner, activityId, teamId);
        return row == null ? null : team(row);
    }

    @Override
    public List<ShopWorkspaceVO.Order> orders(ActivityOwnerVO owner, long activityId, String teamId,
                                              ShopWorkspaceVO.PageRequest page) {
        return dao.orders(owner, activityId, teamId, page.offset(), page.fetchSize()).stream()
                .map(row -> new ShopWorkspaceVO.Order(row.getOutTradeNo(), OrderStatusEnum.valueOf(row.getStatus()))).toList();
    }

    private static ShopWorkspaceVO.ActivityRecord activity(ShopWorkspaceRows.Activity row) {
        return new ShopWorkspaceVO.ActivityRecord(row.getActivityId(), row.getActivityName(),
                ActivityStatusEnum.valueOf(row.getStatus()), !Boolean.FALSE.equals(row.getOpeningEnabled()),
                instant(row.getStartTime()), instant(row.getEndTime()));
    }

    private static ShopWorkspaceVO.Team team(ShopWorkspaceRows.Team row) {
        return new ShopWorkspaceVO.Team(row.getTeamId(), TeamStatusEnum.valueOf(row.getStatus()),
                row.getTargetCount(), row.getCompleteCount(), row.isVirtualCompleted(), row.getVirtualCompletedCount());
    }

    private static Instant instant(Date time) {
        return time == null ? null : time.toInstant();
    }
}
