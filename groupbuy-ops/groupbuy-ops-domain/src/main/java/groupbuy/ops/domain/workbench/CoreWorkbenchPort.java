package groupbuy.ops.domain.workbench;

import groupbuy.ops.domain.workbench.WorkbenchViews.*;

import java.util.List;

/** 核心提供按商城与选定店铺查询的交易数据。 */
public interface CoreWorkbenchPort {
    Page<Order> orders(String mallId, WorkbenchFilter filter);

    Page<Team> teams(String mallId, WorkbenchFilter filter);

    /** 汇总商城范围内组队，不受分页及状态筛选限制。 */
    TeamStatistics teamStatistics(String mallId, WorkbenchFilter filter);

    List<ShopCounts> shopCounts(String mallId, List<String> merchantIds);
}
