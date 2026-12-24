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

    /** 从游标后的商城开始循环分页，停用商城也参加待投递任务的轮询。 */
    List<String> listDispatchMalls(@Param("afterMallId") String afterMallId, @Param("limit") int limit);

    /** 按通道查询已选商城的到期任务，商城列表须非空，每个商城按任务编号取有限数量。 */
    List<MallNotifyTask> listPending(@Param("notifyType") String notifyType, @Param("mallIds") List<String> mallIds,
                                     @Param("perMallLimit") int perMallLimit);

    /** 按事件号重新检查任务是否仍待处理且已到投递时间。 */
    MallNotifyTask findPending(@Param("eventId") String eventId);

    /** 投递前为到期任务记录一次尝试，并设置结果未能写回时的恢复间隔，单位为秒。 */
    int startDelivery(@Param("eventId") String eventId, @Param("expectedNotifyCount") int expectedNotifyCount,
                      @Param("recoveryDelaySeconds") int recoveryDelaySeconds);

    /** 按已记录的尝试次数写回投递结果，重试间隔为空时清除下次投递时间。 */
    int updateDelivery(@Param("eventId") String eventId, @Param("expectedNotifyCount") int expectedNotifyCount,
                       @Param("status") int status, @Param("retryDelaySeconds") Integer retryDelaySeconds);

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
