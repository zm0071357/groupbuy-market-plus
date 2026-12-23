package groupbuy.market.plus.api.dto;

import java.math.BigDecimal;
import java.util.List;

/** 商城和店铺运营工作台的交易查询契约。编号和 ISO-8601 时间以字符串返回。 */
public final class OperationsWorkbenchDTO {
    private OperationsWorkbenchDTO() {}

    /** 页码从 1 开始，hasMore 表示仍有后续记录。 */
    public record Page<T>(List<T> items, int page, int size, boolean hasMore) {}

    /** 订单状态和团结果独立返回。payPrice 是锁单应付金额，单位为元。 */
    public record Order(String outTradeNo, String merchantId, String activityId, String activityName,
                        String teamId, BigDecimal payPrice, String lockedAt, String status, String teamStatus) {}

    /** 以开团时间分页的组队记录，EXPIRED 表示已超时待处理。 */
    public record Team(String teamId, String merchantId, String activityId, String activityName,
                       String status, int targetCount, int completeCount, String startedAt, String endTime,
                       boolean virtualCompleted, int virtualCompletedCount) {}

    /** 组队总数、全部成团数及其中的虚拟成团数。 */
    public record TeamStatistics(long totalTeams, long completedTeams, long virtualCompletedTeams) {}

    /** 店铺在查询时点的实际在售活动及未超时拼团数量。 */
    public record ShopCounts(String merchantId, long activeActivities, long activeTeams) {}
}
