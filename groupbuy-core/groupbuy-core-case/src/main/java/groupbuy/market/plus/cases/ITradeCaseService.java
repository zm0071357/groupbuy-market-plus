package groupbuy.market.plus.cases;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.entity.PreRefundEntity;
import groupbuy.market.plus.domain.trade.model.entity.RefundResEntity;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import lombok.Builder;

/** 拼团交易中需要协调多个领域能力的用例。 */
public interface ITradeCaseService {

    /** 按请求开团或参团，如果已存在相同锁单则返回原订单。 */
    LockOrderEntity lockOrder(LockOrderCommand command) throws Exception;

    /** 已触发重复锁单处理，但重新查询原订单失败。 */
    final class LockReplayLookupException extends RuntimeException {

        /** 保留查询异常供业务入口按原有重试契约处理。 */
        public LockReplayLookupException(RuntimeException failure) {
            super(failure);
        }

        /** 获取重新查询时发生的异常。 */
        public RuntimeException originalFailure() {
            return (RuntimeException) getCause();
        }
    }

    /** 校验订单归属和用户后，以原订单的来源渠道执行商城退单。 */
    RefundResEntity refundMallOrder(PreRefundEntity request) throws Exception;

    /** 按认证商城和商家查找订单，并补全组队进度及退款结果。 */
    MallOrderStatus queryMallOrder(ActivityOwnerVO owner, String outTradeNo);

    /** 锁单所需的业务参数，历史调用使用空归属并携带原回调配置。 */
    @Builder
    record LockOrderCommand(ActivityOwnerVO owner, String userId, String outTradeNo, String goodsId,
                            Long activityId, String teamId, String inviteId, Long tierId, Boolean skipGroup,
                            String source, String channel, String teamResultCallbackUrl, NotifyConfigVO notifyConfig) {
    }

    /** 商城查单聚合结果，组队进度和退款结果可为空。 */
    record MallOrderStatus(LockOrderEntity order, TeamProgressVO team, MallRefundResultVO refund) {
    }
}
