package groupbuy.market.plus.domain.trade.adapter.repository;

import groupbuy.market.plus.domain.trade.model.valobj.OperationsWorkbenchVO;
import groupbuy.market.plus.domain.trade.model.valobj.TeamCompletionStatisticsVO;

import java.time.Instant;
import java.util.List;

/** 为运营工作台提供按商城和店铺隔离的交易只读视图。 */
public interface OperationsWorkbenchRepository {
    /** 订单列表按锁单时间排序，商城单号精确查询沿用商城内唯一口径。 */
    List<OperationsWorkbenchVO.Order> orders(OperationsWorkbenchVO.Query query, Instant now);

    /** 组队列表按开团时间排序，可筛选当前运营视图中的状态。 */
    List<OperationsWorkbenchVO.Team> teams(OperationsWorkbenchVO.Query query, Instant now);

    /** 汇总同一查询范围的全部组队及成团结果。 */
    TeamCompletionStatisticsVO teamStatistics(OperationsWorkbenchVO.Query query);

    /** 返回本商城当前页店铺在指定时点的计数，包含没有记录的店铺。 */
    List<OperationsWorkbenchVO.ShopCounts> shopCounts(String mallId, List<String> merchantIds, Instant now);
}
