package groupbuy.market.plus.api.dto;

import java.util.List;

/** 供运营工作区使用的单店只读响应。 */
public final class ShopWorkspaceDTO {
    private ShopWorkspaceDTO() {}

    public record Page<T>(List<T> items, int page, int size, boolean hasMore) {}

    public record Activity(String activityId, String activityName, List<String> goodsNames, String status,
                           String startTime, String endTime) {}

    public record ActivityDetail(String activityId, String activityName, List<String> goodsNames, String status,
                                 String startTime, String endTime, Page<Team> teams, OperationsWorkbenchDTO.TeamStatistics teamStatistics) {}

    public record Team(String teamId, String status, int targetCount, int completeCount,
                       boolean virtualCompleted, int virtualCompletedCount) {}

    public record TeamDetail(String teamId, String status, int targetCount, int completeCount, Page<Order> orders,
                             boolean virtualCompleted, int virtualCompletedCount) {}

    public record Order(String outTradeNo, String status) {}
}
