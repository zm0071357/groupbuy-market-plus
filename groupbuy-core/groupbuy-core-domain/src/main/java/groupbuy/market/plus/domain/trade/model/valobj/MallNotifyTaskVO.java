package groupbuy.market.plus.domain.trade.model.valobj;

/** 中台按商城分页查看的对外通知状态。 */
public record MallNotifyTaskVO(long id, String eventId, String merchantId, String teamId, String outTradeNo,
                               MallTradeEventVO.Type type, int notifyStatus, int notifyCount, String refundStatus) {
}
