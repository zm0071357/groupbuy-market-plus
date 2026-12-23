package groupbuy.market.plus.domain.trade.model.valobj;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;

/** 可尝试关闭的超时商城组队及开团时绑定的回调配置。 */
public record TimedOutMallTeamVO(ActivityOwnerVO owner, Long activityId, String teamId, NotifyConfigVO notifyTarget) {
}
