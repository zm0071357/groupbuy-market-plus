package groupbuy.market.plus.infrastructure.adapter.repository;

import groupbuy.market.plus.domain.trade.adapter.repository.OperationsWorkbenchRepository;
import groupbuy.market.plus.domain.trade.model.valobj.OperationsWorkbenchVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamCompletionStatisticsVO;
import groupbuy.market.plus.infrastructure.dao.OperationsWorkbenchDao;
import groupbuy.market.plus.infrastructure.dao.po.OperationsWorkbenchRows;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 将无消费者个人资料的交易投影转换为领域只读视图。 */
@Repository
public class OperationsWorkbenchRepositoryImpl implements OperationsWorkbenchRepository {
    private final OperationsWorkbenchDao dao;

    public OperationsWorkbenchRepositoryImpl(OperationsWorkbenchDao dao) {
        this.dao = dao;
    }

    @Override
    public List<OperationsWorkbenchVO.Order> orders(OperationsWorkbenchVO.Query query, Instant now) {
        return dao.orders(query, now).stream().map(row -> new OperationsWorkbenchVO.Order(row.getOutTradeNo(),
                row.getMerchantId(), row.getActivityId(), row.getActivityName(), row.getTeamId(), row.getPayPrice(),
                row.getLockedAt(), OrderStatusEnum.valueOf(row.getStatus()),
                row.getTeamStatus() == null ? null : OperationsWorkbenchVO.TeamState.ofQueryCode(row.getTeamStatus()))).toList();
    }

    @Override
    public List<OperationsWorkbenchVO.Team> teams(OperationsWorkbenchVO.Query query, Instant now) {
        return dao.teams(query, now).stream().map(row -> new OperationsWorkbenchVO.Team(row.getTeamId(),
                row.getMerchantId(), row.getActivityId(), row.getActivityName(),
                OperationsWorkbenchVO.TeamState.ofQueryCode(row.getStatus()), row.getTargetCount(), row.getCompleteCount(),
                row.getStartedAt(), row.getEndTime(), row.isVirtualCompleted(), row.getVirtualCompletedCount())).toList();
    }

    @Override
    public TeamCompletionStatisticsVO teamStatistics(OperationsWorkbenchVO.Query query) {
        var row = dao.teamStatistics(query);
        return new TeamCompletionStatisticsVO(row.getTotalTeams(), row.getCompletedTeams(), row.getVirtualCompletedTeams());
    }

    @Override
    public List<OperationsWorkbenchVO.ShopCounts> shopCounts(String mallId, List<String> merchantIds, Instant now) {
        var activities = totals(dao.activeActivities(mallId, merchantIds, now));
        var teams = totals(dao.activeTeams(mallId, merchantIds, now));
        return merchantIds.stream().map(id -> new OperationsWorkbenchVO.ShopCounts(id,
                activities.getOrDefault(id, 0L), teams.getOrDefault(id, 0L))).toList();
    }

    private static Map<String, Long> totals(List<OperationsWorkbenchRows.Count> rows) {
        // SQL 已按店铺分组，每个店铺最多对应一个汇总结果。
        return rows.stream().collect(Collectors.toMap(OperationsWorkbenchRows.Count::getMerchantId,
                OperationsWorkbenchRows.Count::getTotal));
    }
}
