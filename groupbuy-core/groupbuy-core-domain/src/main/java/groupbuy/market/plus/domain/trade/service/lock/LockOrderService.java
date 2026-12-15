package groupbuy.market.plus.domain.trade.service.lock;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.entity.GroupBuyTeamEntity;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.entity.OrderDetailEntity;
import groupbuy.market.plus.domain.trade.model.entity.UserEntity;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupBalanceVO;

public interface LockOrderService {

    /**
     * 锁单
     * @param userEntity 用户信息
     * @param groupBuyTeamEntity 拼团组队信息
     * @param orderDetailEntity 订单详情信息
     * @return
     */
    LockOrderEntity lockOrder(UserEntity userEntity, GroupBuyTeamEntity groupBuyTeamEntity, OrderDetailEntity orderDetailEntity) throws Exception;

    /**
     * 获取未支付的锁单订单
     * @param userId 用户ID
     * @param outTradeNo 外部交易单号
     * @return
     */
    LockOrderEntity getNoPayLockOrderByOutTradeNo(String userId, String outTradeNo);

    /**
     * 获取拼团进度
     * @param teamId 组队ID
     * @return
     */
    TeamProgressVO getTeamProgress(String teamId);



    /** 获取用户在当前来源渠道的免拼次数与累计进度。 */
    SkipGroupBalanceVO getSkipGroupBalance(String userId, String source, String channel);

    /** 查询商城及店铺范围内的用户免拼机会。 */
    SkipGroupBalanceVO getSkipGroupBalance(ActivityOwnerVO owner, String userId, String source, String channel);

}
