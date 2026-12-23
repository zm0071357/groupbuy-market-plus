package groupbuy.market.plus.domain.activity.adapter.repository;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopWorkspaceVO;
import groupbuy.market.plus.domain.trade.model.valobj.TeamCompletionStatisticsVO;

import java.util.List;
import java.util.Map;

/** 按商铺归属读取工作区所需的活动和交易摘要。 */
public interface ShopWorkspaceRepository {
    /** 查询指定店铺的活动页。 */
    List<ShopWorkspaceVO.ActivityRecord> activities(ActivityOwnerVO owner, ShopWorkspaceVO.PageRequest page);

    /** 在指定店铺内查询活动。 */
    ShopWorkspaceVO.ActivityRecord activity(ActivityOwnerVO owner, long activityId);

    /** 批量查询指定店铺活动使用的商品名称。 */
    Map<Long, List<String>> products(ActivityOwnerVO owner, List<Long> activityIds);

    /** 查询指定店铺和活动的组队页。 */
    List<ShopWorkspaceVO.Team> teams(ActivityOwnerVO owner, long activityId, ShopWorkspaceVO.PageRequest page);

    /** 汇总指定店铺活动的组队和成团结果。 */
    TeamCompletionStatisticsVO teamStatistics(ActivityOwnerVO owner, long activityId);

    /** 在指定店铺和活动内查询组队。 */
    ShopWorkspaceVO.Team team(ActivityOwnerVO owner, long activityId, String teamId);

    /** 查询指定店铺和组队的参与订单页。 */
    List<ShopWorkspaceVO.Order> orders(ActivityOwnerVO owner, long activityId, String teamId, ShopWorkspaceVO.PageRequest page);
}
