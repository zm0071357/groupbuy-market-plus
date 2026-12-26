package groupbuy.sdk.server.notify;

import java.util.List;
import java.util.ArrayList;
import java.util.Collections;
import lombok.Getter;

/** 专用于隔离的联调数据。禁止调用商城正式订单、支付、库存和履约处理器。 */
@FunctionalInterface
public interface SimulationHandler {
    /** 仅在已接收本次模拟步骤时返回 true。相同事件号可能被连续发送两次。 */
    boolean receive(Event test);

    /** 不包含用户身份、金额或任何正式订单号。 */
    @Getter
    final class Event {
        private final String mallId, eventId, scenario, action;
        private final List<String> orders;

        Event(String mallId, String eventId, String scenario, String action, List<String> orders) {
            this.mallId = mallId;
            this.eventId = eventId;
            this.scenario = scenario;
            this.action = action;
            this.orders = Collections.unmodifiableList(new ArrayList<>(orders));
        }
    }
}
