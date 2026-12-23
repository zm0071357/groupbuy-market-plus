package groupbuy.market.plus.domain.trade.model.valobj;

import groupbuy.market.plus.domain.trade.model.entity.PreRefundEntity;

/** 本批组队中的有效订单及其稳定分页游标。 */
public record TimeoutOrderVO(long id, PreRefundEntity order) {
}
