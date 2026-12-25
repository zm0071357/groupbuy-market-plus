package groupbuy.market.plus.infrastructure.adapter.repository;

import com.alibaba.fastjson2.JSON;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.domain.trade.adapter.repository.MallTradeNotificationRepository;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyCandidateVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyTaskVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallTradeEventVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.infrastructure.dao.MallNotifyTaskDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamOrderDao;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeamOrder;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import groupbuy.market.plus.infrastructure.dao.po.MallNotifyTask;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/** 把商城通知和退款结果映射到独立的通知任务记录。 */
@Repository
public class MallTradeNotificationRepositoryImpl implements MallTradeNotificationRepository {

    @Resource
    private MallNotifyTaskDao dao;

    @Resource
    private SkipGroupLedger skipGroupLedger;

    @Resource
    private GroupBuyTeamOrderDao orders;

    @Override
    @Transactional
    public boolean confirmFullRefund(ActivityOwnerVO owner, String outTradeNo, MallRefundResultVO result) {
        GroupBuyTeamOrder key = GroupBuyTeamOrder.builder().mallId(owner.getMallId())
                .merchantId(owner.getMerchantId()).outTradeNo(outTradeNo).build();
        GroupBuyTeamOrder order = orders.lockRefundedMallOrder(key);
        if (order == null || !outTradeNo.equals(order.getOutTradeNo())
                || dao.findRefund(owner.getMallId(), owner.getMerchantId(), outTradeNo, null) != null) {
            return false;
        }
        Date completed = Date.from(result.completedAt());
        if (order.getOutRefundNo() != null) {
            if (!order.getOutRefundNo().equals(result.outRefundNo()) || !completed.equals(order.getOutRefundNoCompleteTime())) {
                throw new AppException(ResponseCodeEnum.E0014.getCode(), "退款结果与已有终态冲突");
            }
            return true;
        }
        if (completed.before(order.getOutTradeNoPayTime())) {
            throw new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), "退款完成时间早于支付时间");
        }
        key.setOrderId(order.getOrderId());
        key.setOutRefundNo(result.outRefundNo());
        key.setOutRefundNoCompleteTime(completed);
        if (orders.confirmMallRefund(key) != 1) {
            throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
        }
        skipGroupLedger.revokeEarning(order.getOrderId());
        return true;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(MallTradeEventVO event, NotifyConfigVO callback) {
        if (callback == null || callback.getNotifyTypeEnum() == null) {
            throw new IllegalStateException("组队未绑定结果回调方式");
        }
        NotifyTypeEnum type = callback.getNotifyTypeEnum();
        boolean http = type == NotifyTypeEnum.HTTP;
        String callbackUrl = http ? callback.getNotifyUrl() : null;
        String routingKey = http ? null : callback.getNotifyMQ();
        String exchange = http ? null : callback.getNotifyExchange();
        if (http && (callbackUrl == null || callbackUrl.isBlank())) {
            throw new IllegalStateException("组队未绑定结果回调地址");
        }
        if (!http && (exchange == null || exchange.isBlank() || routingKey == null || routingKey.isBlank())) {
            throw new IllegalStateException("组队未绑定完整的 MQ 回调目标");
        }
        if (!http && routingKey.endsWith(".#")) {
            // 新组队快照保存商城绑定，任务落库前补全事件；旧精确路由继续原样发送。
            String expectedBinding = MallNotificationConfigVO.topicBindingKey(event.mallId());
            if (!routingKey.equals(expectedBinding)) {
                throw new IllegalStateException("组队的 MQ 路由不属于当前商城");
            }
            routingKey = routingKey.substring(0, routingKey.length() - 1) + event.type().routingSuffix();
        }
        String payload = JSON.toJSONString(event);
        MallNotifyTask task = MallNotifyTask.builder().eventId(event.eventId()).mallId(event.mallId())
                .merchantId(event.merchantId()).activityId(event.activityId()).teamId(event.teamId())
                .outTradeNo(event.outTradeNo()).taskType(event.type().code()).parameterJson(payload)
                .notifyType(type.getType()).notifyUrl(callbackUrl).notifyMQ(routingKey).notifyExchange(exchange)
                .build();
        try {
            if (dao.enqueue(task) != 1) {
                throw new IllegalStateException("商城通知任务未落库");
            }
        } catch (DuplicateKeyException conflict) {
            MallNotifyTask existing = dao.findForUpdate(event.eventId());
            if (existing == null || !payload.equals(existing.getParameterJson())
                    || !Objects.equals(task.getNotifyType(), existing.getNotifyType())
                    || !Objects.equals(task.getNotifyUrl(), existing.getNotifyUrl())
                    || !Objects.equals(task.getNotifyMQ(), existing.getNotifyMQ())
                    || !Objects.equals(task.getNotifyExchange(), existing.getNotifyExchange())) {
                throw conflict;
            }
        }
    }

    @Override
    public List<String> listDispatchMalls(String afterMallId, int limit) {
        return dao.listDispatchMalls(afterMallId, limit);
    }

    @Override
    public List<MallNotifyCandidateVO> listPending(NotifyTypeEnum notifyType, List<String> mallIds, int perMallLimit) {
        if (mallIds.isEmpty()) {
            return List.of();
        }
        return dao.listPending(notifyType.getType(), mallIds, perMallLimit).stream()
                .map(task -> new MallNotifyCandidateVO(task.getMallId(), task.getEventId()))
                .toList();
    }

    @Override
    public List<MallNotifyTaskVO> listForMall(String mallId, long afterId, int limit) {
        return dao.listForMall(mallId, afterId, limit).stream().map(task ->
                new MallNotifyTaskVO(task.getId(), task.getEventId(), task.getMerchantId(), task.getTeamId(),
                        task.getOutTradeNo(), MallTradeEventVO.Type.fromCode(task.getTaskType()), task.getNotifyStatus(),
                        task.getNotifyCount(), task.getRefundStatus())).toList();
    }

    @Override
    public boolean retry(String mallId, String eventId) {
        return dao.retry(mallId, eventId) == 1;
    }

    @Override
    @Transactional
    public boolean completeRefund(ActivityOwnerVO owner, String eventId, String outTradeNo, MallRefundResultVO result) {
        boolean applied = dao.completeRefund(owner.getMallId(), owner.getMerchantId(), outTradeNo, eventId, result.status(),
                result.outRefundNo(), result.completedAt() == null ? null : Date.from(result.completedAt())) == 1;
        // 原通知唯一绑定整单退款。只有首次成功落库才撤销贡献，失败及重复上报不动账户。
        if (applied && "SUCCEEDED".equals(result.status())) {
            String prefix = "MALL_REFUND:";
            if (!eventId.startsWith(prefix) || eventId.length() == prefix.length()) {
                throw new IllegalStateException("退款请求未关联拼团订单");
            }
            skipGroupLedger.revokeEarning(eventId.substring(prefix.length()));
        }
        return applied;
    }

    @Override
    public MallRefundResultVO findRefund(ActivityOwnerVO owner, String outTradeNo, String eventId) {
        MallNotifyTask task = dao.findRefund(owner.getMallId(), owner.getMerchantId(), outTradeNo, eventId);
        if (task == null && eventId == null) {
            GroupBuyTeamOrder order = orders.findMallOrder(GroupBuyTeamOrder.builder().mallId(owner.getMallId())
                    .merchantId(owner.getMerchantId()).outTradeNo(outTradeNo).build());
            return order == null || order.getOutRefundNo() == null || order.getOutRefundNoCompleteTime() == null
                    ? null : new MallRefundResultVO("SUCCEEDED", order.getOutRefundNo(), order.getOutRefundNoCompleteTime().toInstant());
        }
        if (task == null) {
            return null;
        }
        Date completedAt = task.getCompletedAt();
        return new MallRefundResultVO(task.getRefundStatus(), task.getOutRefundNo(),
                completedAt == null ? null : completedAt.toInstant());
    }

}
