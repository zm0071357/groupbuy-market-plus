package groupbuy.sdk.server.notify;

import groupbuy.sdk.model.*;

/** 商城事务提交后同步返回，业务动作由商城可靠任务继续执行。 */
public interface TradeNotificationHandler {
    /** 对真实履约清单逐单检查当前状态。 */
    Receipt onTeamCompleted(TeamCompleted event);
    /** 逐单核实实际支付状态，分别退款或关单。 */
    Receipt onTeamTimeout(TeamTimeout event);
    /** 只核实指定单笔订单。 */
    Receipt onOrderCloseRequired(OrderCloseRequired event);
}
