package groupbuy.market.plus.domain.trade.model.valobj;

/** 待投递事件的标识和商城归属，用于按商城轮转扫描。 */
public record MallNotifyCandidateVO(String mallId, String eventId) {
}
