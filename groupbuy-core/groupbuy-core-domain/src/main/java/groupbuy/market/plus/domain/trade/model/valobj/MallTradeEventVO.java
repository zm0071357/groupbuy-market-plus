package groupbuy.market.plus.domain.trade.model.valobj;

import java.math.BigDecimal;
import java.util.List;

/** 商城收到的交易事件，退款金额以元计。 */
public record MallTradeEventVO(String eventId, Type type, String mallId, String merchantId,
                               Long activityId, String teamId, String orderId, String outTradeNo,
                               List<String> outTradeNos, String refundRequestId, BigDecimal refundAmount,
                               String completionMode, Integer realPaidCount, Integer virtualFilledCount) {

    /** 回调业务动作，编号与 notify_task.task_type 对应。 */
    public enum Type {
        TEAM_COMPLETED(6),
        ORDER_CLOSE_REQUIRED(7),
        ORDER_REFUND_REQUIRED(8),
        TEAM_TIMEOUT(9);

        private final int code;

        Type(int code) {
            this.code = code;
        }

        /** 返回任务表保存的类型编号。 */
        public int code() {
            return code;
        }

        /** 识别商城通知任务类型。 */
        public static Type fromCode(int code) {
            return switch (code) {
                case 6 -> TEAM_COMPLETED;
                case 7 -> ORDER_CLOSE_REQUIRED;
                case 8 -> ORDER_REFUND_REQUIRED;
                case 9 -> TEAM_TIMEOUT;
                default -> throw new IllegalArgumentException("未知商城通知类型");
            };
        }
    }
}
