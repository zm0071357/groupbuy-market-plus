package groupbuy.market.plus.domain.trade.model.valobj;

import java.math.BigDecimal;
import java.time.Instant;

/** 只读运营视图，独立表达订单状态和所在团结果。 */
public final class OperationsWorkbenchVO {
    private OperationsWorkbenchVO() {}

    /** 所有读共享商城归属、可选店铺、分页和半开时间区间。 */
    public record Query(String mallId, String merchantId, Long activityId, String teamId, String outTradeNo,
                        Integer status, Instant from, Instant to, int limit, long offset) {}

    /** 商城单号和锁单时确定的应付金额。 */
    public record Order(String outTradeNo, String merchantId, long activityId, String activityName, String teamId,
                        BigDecimal payPrice, Instant lockedAt, OrderStatusEnum status, TeamState teamStatus) {}

    /** 组队进度和运营状态。 */
    public record Team(String teamId, String merchantId, long activityId, String activityName, TeamState status,
                       int targetCount, int completeCount, Instant startedAt, Instant endTime,
                       boolean virtualCompleted, int virtualCompletedCount) {}

    /** 已超时但尚未流转的组队在查询中单独展示，存储状态由既有交易流程管理。 */
    public enum TeamState {
        PROGRESS, COMPLETE, FAIL, COMPLETE_REFUND, EXPIRED;

        /** 将查询投影状态转换为视图状态。 */
        public static TeamState ofQueryCode(int code) {
            return code == 4 ? EXPIRED : valueOf(TeamStatusEnum.valueOf(code).name());
        }

        /** EXPIRED 使用只读投影码，其他状态沿用交易持久化值。 */
        public int queryCode() {
            return this == EXPIRED ? 4 : TeamStatusEnum.valueOf(name()).getStatus();
        }
    }

    /** 查询时点的店铺在售和进行中总数。 */
    public record ShopCounts(String merchantId, long activeActivities, long activeTeams) {}
}
