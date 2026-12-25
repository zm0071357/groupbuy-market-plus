package groupbuy.market.plus.domain.trade.adapter.repository;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyCandidateVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyTaskVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallTradeEventVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;

import java.util.List;

/** 商城通知任务的持久化和退款执行结果查询。 */
public interface MallTradeNotificationRepository {

    /** 在当前业务事务保存事件及开团时确定的通知目标。相同事件及目标重入时保留已有任务。 */
    void enqueue(MallTradeEventVO event, NotifyConfigVO target);

    /** 从上次扫描的商城之后轮转读取一页商城，包含仍有历史任务的已停用商城。 */
    List<String> listDispatchMalls(String afterMallId, int limit);

    /** 按通道读取这些商城已到期的任务，每家商城最多取指定数量。 */
    List<MallNotifyCandidateVO> listPending(NotifyTypeEnum notifyType, List<String> mallIds, int perMallLimit);

    /** 按商城和任务主键游标分页。 */
    List<MallNotifyTaskVO> listForMall(String mallId, long afterId, int limit);

    /** 恢复该商城下的失败任务，仍使用原事件标识。 */
    boolean retry(String mallId, String eventId);

    /** 无历史退款任务的商城整单退款确认，与贡献冲回在同一事务提交。 */
    boolean confirmFullRefund(ActivityOwnerVO owner, String outTradeNo, MallRefundResultVO result);

    /** 尝试写入一次退款终态。 */
    boolean completeRefund(ActivityOwnerVO owner, String eventId, String outTradeNo, MallRefundResultVO result);

    /** 按归属、订单号和退款请求号查结果，未找到返回 null。 */
    MallRefundResultVO findRefund(ActivityOwnerVO owner, String outTradeNo, String eventId);
}
