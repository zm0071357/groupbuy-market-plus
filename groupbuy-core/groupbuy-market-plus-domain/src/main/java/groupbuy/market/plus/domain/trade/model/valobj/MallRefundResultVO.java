package groupbuy.market.plus.domain.trade.model.valobj;

import java.time.Instant;

/** 商城执行退款的业务状态，独立于回调送达状态。 */
public record MallRefundResultVO(String status, String outRefundNo, Instant completedAt) {
}
