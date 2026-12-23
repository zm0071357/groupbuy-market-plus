package groupbuy.ops.api.workbench.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 三个运营工作台的对外视图及过滤条件。 */
public final class OperationsWorkbenchDTO {
    private OperationsWorkbenchDTO() {}

    public record Inbox(long pendingReview, long pendingActivation) {}

    public record QueueItem(String id, String name, String applicantName, Instant queuedAt) {}

    public record QueuePage(List<QueueItem> items, String nextAfterId) {}

    public record Page<T>(List<T> items, int page, int size, boolean hasMore) {}

    public record Tier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice, Integer minimumRealPaidCount) {}

    public record Daily(String id, String merchantId, String shopName, long version, String status, String skuId,
                        String goodsName, BigDecimal originalPrice, String name, String playType,
                        Instant startTime, Instant endTime, int validMinutes, int userLimit, List<Tier> tiers,
                        BigDecimal skipGroupPrice, String activityId, String reason) {}

    public record Home(List<Daily> attention, List<Daily> upcoming, List<Daily> active) {}

    public record Shop(String merchantId, String externalShopId, String shopName, String shopEligibility,
                       long activeActivities, long activeTeams) {}

    public record Campaign(String id, String name, String status, Instant startTime, Instant endTime,
                           long participatingShops, long activeSkus) {}

    public record Submission(String id, String merchantId, String shopName, String skuId, String status,
                             String activityId, String reason) {}

    public record Order(String outTradeNo, String merchantId, String shopName, String activityId, String activityName,
                        String teamId, BigDecimal payPrice, Instant lockedAt, String status, String teamStatus) {}

    public record Team(String teamId, String merchantId, String shopName, String activityId, String activityName,
                       String status, int targetCount, int completeCount, Instant startedAt, Instant endTime,
                       boolean virtualCompleted, int virtualCompletedCount) {}

    /** 组队总数、全部成团数及其中的虚拟成团数。 */
    public record TeamStatistics(long totalTeams, long completedTeams, long virtualCompletedTeams) {}

    public record TradeQuery(String merchantId, Long activityId, String teamId, String outTradeNo, String status,
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                             Integer page, Integer size) {}
}
