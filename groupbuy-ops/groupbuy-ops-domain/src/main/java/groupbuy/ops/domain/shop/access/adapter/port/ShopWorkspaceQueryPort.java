package groupbuy.ops.domain.shop.access.adapter.port;

import groupbuy.ops.domain.workbench.WorkbenchViews.TeamStatistics;

import java.util.List;

/** 读取本商城指定店铺的拼团业务结果。 */
public interface ShopWorkspaceQueryPort {
    /** 分页查询店铺活动。 */
    Page<Activity> activities(String mallId, String merchantId, int page, int size);

    /** 查询活动详情和组队。 */
    ActivityDetail activity(String mallId, String merchantId, long activityId, int page, int size);

    /** 查询组队详情和拼团订单。 */
    TeamDetail team(String mallId, String merchantId, long activityId, String teamId, int page, int size);

    /** 一页记录，页码从 1 开始。 */
    record Page<T>(List<T> items, int page, int size, boolean hasMore) {}

    /** 拼团活动只读视图，开始和结束时间使用 ISO-8601。 */
    record Activity(String activityId, String activityName, List<String> goodsNames, String status,
                    String startTime, String endTime) {}

    /** 拼团活动及分页组队。 */
    record ActivityDetail(String activityId, String activityName, List<String> goodsNames, String status,
                          String startTime, String endTime, Page<Team> teams, TeamStatistics teamStatistics) {}

    /** 组队进度和执行状态。 */
    record Team(String teamId, String status, int targetCount, int completeCount,
                boolean virtualCompleted, int virtualCompletedCount) {}

    /** 组队详情及分页拼团订单。 */
    record TeamDetail(String teamId, String status, int targetCount, int completeCount, Page<Order> orders,
                      boolean virtualCompleted, int virtualCompletedCount) {}

    /** 商城交易编号和拼团侧订单状态。 */
    record Order(String outTradeNo, String status) {}
}
