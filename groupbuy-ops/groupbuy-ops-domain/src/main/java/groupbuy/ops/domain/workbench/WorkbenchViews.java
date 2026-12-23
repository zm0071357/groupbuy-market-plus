package groupbuy.ops.domain.workbench;

import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 三个工作台使用的经营查询视图。 */
public final class WorkbenchViews {
    private WorkbenchViews() {}

    public record Page<T>(List<T> items, int page, int size, boolean hasMore) {
        public static <T> Page<T> from(List<T> rows, int page, int size) {
            return new Page<>(rows.stream().limit(size).toList(), page, size, rows.size() > size);
        }
    }

    public record Inbox(long pendingReview, long pendingActivation) {}

    public record QueueItem(String id, String name, String applicantName, Instant queuedAt) {}

    public record QueuePage(List<QueueItem> items, String nextAfterId) {}

    public record Shop(String merchantId, String externalShopId, String shopName, String shopEligibility,
                       long activeActivities, long activeTeams) {}

    public record ShopCounts(String merchantId, long activeActivities, long activeTeams) {}

    public record Campaign(String id, String name, String status, Instant startTime, Instant endTime,
                           long participatingShops, long activeSkus) {}

    public record Submission(String id, String merchantId, String shopName, String skuId, String status,
                             String activityId, String reason) {}

    public record Daily(String id, String merchantId, String shopName, long version, String status,
                        String goodsName, BigDecimal originalPrice, ShopDailyActivity.Spec settings,
                        String activityId, String reason) {}

    public record Home(List<Daily> attention, List<Daily> upcoming, List<Daily> active) {}

    public record Order(String outTradeNo, String merchantId, String shopName, String activityId, String activityName,
                        String teamId, BigDecimal payPrice, Instant lockedAt, String status, String teamStatus) {}

    public record Team(String teamId, String merchantId, String shopName, String activityId, String activityName,
                       String status, int targetCount, int completeCount, Instant startedAt, Instant endTime,
                       boolean virtualCompleted, int virtualCompletedCount) {}

    /** 组队总数、全部成团数及其中的虚拟成团数。 */
    public record TeamStatistics(long totalTeams, long completedTeams, long virtualCompletedTeams) {}
}
