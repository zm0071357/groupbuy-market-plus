package groupbuy.market.plus.domain.activity.model.valobj;

import groupbuy.market.plus.domain.trade.model.valobj.ActivityStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamCompletionStatisticsVO;
import groupbuy.market.plus.types.exception.AppException;

import java.time.Instant;
import java.util.List;

/** 本店活动、组队和参与订单的只读模型。 */
public final class ShopWorkspaceVO {
    private ShopWorkspaceVO() {}

    public record PageRequest(int page, int size) {
        public PageRequest {
            if (page < 1 || size < 1 || size > 100) {
                throw new AppException("SHOP_SSO_INVALID_REQUEST", "分页参数无效");
            }
        }

        /** 多取一条判断是否还有下一页。 */
        public int fetchSize() {
            return size + 1;
        }

        public long offset() {
            return ((long) page - 1) * size;
        }

        /** 去掉分页探测行，保留请求页码和页大小。 */
        public <T> Page<T> result(List<T> rows) {
            boolean hasMore = rows.size() > size;
            return new Page<>(hasMore ? List.copyOf(rows.subList(0, size)) : List.copyOf(rows), page, size, hasMore);
        }
    }

    public record Page<T>(List<T> items, int page, int size, boolean hasMore) {}

    public record ActivityRecord(long activityId, String activityName, ActivityStatusEnum status, boolean openingEnabled,
                                 Instant startTime, Instant endTime) {
        /** 按活动原状态、开团开关和售卖时间展示状态。 */
        public Activity view(List<String> goodsNames, Instant now) {
            return new Activity(activityId, activityName, goodsNames, stateAt(now), startTime, endTime);
        }

        private ActivityState stateAt(Instant now) {
            return switch (status) {
                case CREATE -> ActivityState.DRAFT;
                case OVERDUE -> ActivityState.ENDED;
                case ABANDONED -> ActivityState.OFFLINE;
                case EFFECTIVE -> {
                    if (!openingEnabled) yield ActivityState.OFFLINE;
                    if (endTime != null && !now.isBefore(endTime)) yield ActivityState.ENDED;
                    if (startTime != null && now.isBefore(startTime)) yield ActivityState.SCHEDULED;
                    yield ActivityState.ACTIVE;
                }
            };
        }
    }

    public enum ActivityState {
        DRAFT, SCHEDULED, ACTIVE, ENDED, OFFLINE
    }

    public record Activity(long activityId, String activityName, List<String> goodsNames, ActivityState status,
                           Instant startTime, Instant endTime) {}

    public record ActivityDetail(Activity activity, Page<Team> teams, TeamCompletionStatisticsVO teamStatistics) {}

    public record Team(String teamId, TeamStatusEnum status, int targetCount, int completeCount,
                       boolean virtualCompleted, int virtualCompletedCount) {}

    public record TeamDetail(Team team, Page<Order> orders) {}

    public record Order(String outTradeNo, OrderStatusEnum status) {}
}
