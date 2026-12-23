package groupbuy.market.plus.domain.trade.model.valobj;

import java.util.Date;

/** 已过补报窗口的组队及其稳定分页游标。 */
public record TimeoutTeamVO(long id, String teamId, Date deadline) {
}
