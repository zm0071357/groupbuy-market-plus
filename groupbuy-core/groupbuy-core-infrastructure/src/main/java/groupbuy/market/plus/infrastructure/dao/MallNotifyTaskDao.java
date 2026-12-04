package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.infrastructure.dao.po.MallNotifyTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/** 商城回调事件在已有任务表内独立查询和写回。 */
@Mapper
public interface MallNotifyTaskDao {

    /** 插入新商城任务。 */
    int enqueue(MallNotifyTask task);

    /** 唯一键冲突后锁定读取已提交的同一事件。 */
    MallNotifyTask findForUpdate(@Param("eventId") String eventId);

    /** 查询仍可投递的商城事件号。 */
    List<String> listPending(@Param("limit") int limit);

    /** 按事件号重新检查待投递状态。 */
    MallNotifyTask findPending(@Param("eventId") String eventId);

    /** 记录一次投递结果。 */
    int updateDelivery(@Param("eventId") String eventId, @Param("status") int status);

    /** 按商城和游标读取操作台任务列表。 */
    List<MallNotifyTask> listForMall(@Param("mallId") String mallId, @Param("afterId") long afterId,
                                     @Param("limit") int limit);

    /** 将商城名下已失败的事件恢复为待重试。 */
    int retry(@Param("mallId") String mallId, @Param("eventId") String eventId);

    /** 按归属和请求号写入待处理退款的最终结果。 */
    int completeRefund(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                       @Param("outTradeNo") String outTradeNo, @Param("eventId") String eventId,
                       @Param("status") String status, @Param("outRefundNo") String outRefundNo,
                       @Param("completedAt") Date completedAt);

    /** 查找属于指定商城订单的退款结果，可用退款请求号进一步限制。 */
    MallNotifyTask findRefund(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                             @Param("outTradeNo") String outTradeNo, @Param("eventId") String eventId);
}
