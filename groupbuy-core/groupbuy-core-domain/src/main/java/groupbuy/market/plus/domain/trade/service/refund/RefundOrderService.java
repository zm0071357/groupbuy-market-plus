package groupbuy.market.plus.domain.trade.service.refund;

import groupbuy.market.plus.domain.trade.adapter.event.OrderRefundMessage;
import groupbuy.market.plus.domain.trade.adapter.event.OrderRefundSuccessMessage;
import groupbuy.market.plus.domain.trade.model.entity.*;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;

import java.util.List;
import java.util.Map;

public interface RefundOrderService {

    /**
     * 退单
     * @param preRefundEntity
     * @return
     */
    RefundResEntity refundOrder(PreRefundEntity preRefundEntity) throws Exception;

    /**
     * 恢复锁单量
     * @param orderRefundMessage
     */
    void recoverTeamLockStock(OrderRefundMessage orderRefundMessage) throws Exception;

    /**
     * 记录历史拼团订单的外部退款单号和完成时间。
     * @return 匹配并更新订单时返回 true，未匹配订单时返回 false
     */
    boolean recordRefundCompletion(OrderRefundSuccessMessage message);

    /** 优先为本批符合条件的商城组队尝试虚拟成团。 */
    void tryVirtualCompletion(List<String> timeoutTeamIdList) throws InterruptedException;

    /** 对本批超时订单逐笔退单，返回各类处理结果数量。 */
    Map<String, Integer> teamTimeoutRefund(List<PreRefundEntity> orders) throws InterruptedException;

    /**
     * 将超时且订单已全部退单的拼团组队标记为失败
     * 需在超时退单、邀请码失效之后执行：未成团退单要求组队为拼单中，邀请码失效按拼单中的超时组队查询
     * @return 标记为失败的组队数量
     */
    Integer teamTimeoutFail(List<String> timeoutTeamIdList);

    /**
     * 获取拼团组队进度
     * @param teamId 拼团组队ID
     * @return
     */
    TeamProgressVO getTeamProgress(String teamId);
}
