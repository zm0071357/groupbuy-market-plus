package groupbuy.market.plus.domain.trade.adapter.port;

/** 按任务标识发送已持久化的商城通知。 */
public interface MallTradeNotificationPort {

    /** 投递一条商城事件并写回结果，未获得任务执行权时跳过。 */
    boolean deliver(String eventId);
}
