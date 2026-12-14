package groupbuy.market.plus.domain.trade.adapter.repository;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyTaskVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallTradeEventVO;

import java.util.List;

/** 商城通知任务的持久化和退款执行结果查询。 */
public interface MallTradeNotificationRepository {

    /** 在当前业务事务保存事件及其回调地址。同一事件重入时保留已有任务。 */
    void enqueue(MallTradeEventVO event, String callbackUrl);

    /** 返回待发送商城事件的稳定标识。 */
    List<String> listPending(int limit);

    /** 按商城和任务主键游标分页。 */
    List<MallNotifyTaskVO> listForMall(String mallId, long afterId, int limit);

    /** 恢复该商城下的失败任务，仍使用原事件标识。 */
    boolean retry(String mallId, String eventId);

    /** 尝试写入一次退款终态。 */
    boolean completeRefund(ActivityOwnerVO owner, String eventId, String outTradeNo, MallRefundResultVO result);

    /** 按归属、订单号和退款请求号查结果，未找到返回 null。 */
    MallRefundResultVO findRefund(ActivityOwnerVO owner, String outTradeNo, String eventId);
}
