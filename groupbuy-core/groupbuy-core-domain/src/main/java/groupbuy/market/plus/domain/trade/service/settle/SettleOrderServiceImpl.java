package groupbuy.market.plus.domain.trade.service.settle;

import com.alibaba.fastjson.JSON;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.aggregate.SettleOrderAggregate;
import groupbuy.market.plus.domain.trade.model.entity.*;
import groupbuy.market.plus.domain.trade.service.task.TaskService;
import groupbuy.market.plus.domain.trade.service.settle.factory.SettleOrderLinkFactory;
import groupbuy.market.plus.types.design.framework.link.multition.chain.BusinessLinkedList;
import groupbuy.market.plus.types.exception.AppException;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;

import java.util.Date;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;

@Slf4j
@Service
public class SettleOrderServiceImpl implements SettleOrderService{

    @Resource
    private TradeRepository tradeRepository;

    @Resource
    private TaskService taskService;

    @Resource
    private BusinessLinkedList<CheckSettleEntity, SettleOrderLinkFactory.DynamicContext, CheckSettleResEntity> settleOrderLink;

    @Resource
    private ThreadPoolExecutor threadPoolExecutor;

    @Override
    public SettleOrderEntity settleOrder(OrderPaySuccessEntity orderPaySuccessEntity) throws Exception {
        LockOrderEntity scopedOrder = null;
        if (orderPaySuccessEntity.getOwner() != null) {
            scopedOrder = scopedOrder(orderPaySuccessEntity);
            if (scopedOrder.getOrderStatusEnum() != OrderStatusEnum.CREATE) {
                return confirmExistingPayment(orderPaySuccessEntity, scopedOrder);
            }
            orderPaySuccessEntity.setOrderId(scopedOrder.getOrderId());
            orderPaySuccessEntity.setSource(scopedOrder.getSource());
            orderPaySuccessEntity.setChannel(scopedOrder.getChannel());
        }
        try {
            return settleNewPayment(orderPaySuccessEntity, scopedOrder);
        } catch (AppException exception) {
            if (scopedOrder == null) {
                throw exception;
            }
            if (ResponseCodeEnum.E0016.getCode().equals(exception.getCode())) {
                // 补报已截止但超时任务尚未运行时，先完成符合条件的虚拟团，再处理迟到付款。
                tradeRepository.completeExpiredVirtualTeam(scopedOrder.getOwner(), scopedOrder.getTeamId());
            } else if (!ResponseCodeEnum.UPDATE_ZERO.getCode().equals(exception.getCode())) {
                throw exception;
            }
            // 另一笔确认或超时退单可能已经先提交。
            LockOrderEntity current = scopedOrder(orderPaySuccessEntity);
            if (current.getOrderStatusEnum() == OrderStatusEnum.CREATE) {
                throw exception;
            }
            return confirmExistingPayment(orderPaySuccessEntity, current);
        }
    }

    private SettleOrderEntity settleNewPayment(OrderPaySuccessEntity orderPaySuccessEntity, LockOrderEntity scopedOrder)
            throws Exception {
        CheckSettleEntity checkSettleEntity = CheckSettleEntity.builder()
                .owner(orderPaySuccessEntity.getOwner())
                .userId(orderPaySuccessEntity.getUserId())
                .source(orderPaySuccessEntity.getSource())
                .channel(orderPaySuccessEntity.getChannel())
                .outTradeNo(orderPaySuccessEntity.getOutTradeNo())
                .outTradeNoPayTime(orderPaySuccessEntity.getOutTradeNoPayTime())
                .build();
        SettleOrderLinkFactory.DynamicContext context = new SettleOrderLinkFactory.DynamicContext();
        context.setLockOrderEntity(scopedOrder);
        CheckSettleResEntity checkSettleResEntity = settleOrderLink.apply(checkSettleEntity, context);
        SettleOrderAggregate settleOrderAggregate = SettleOrderAggregate.builder()
                .lockOrderEntity(scopedOrder)
                .userEntity(UserEntity.builder().userId(orderPaySuccessEntity.getUserId()).build())
                .groupBuyTeamEntity(GroupBuyTeamEntity.builder()
                        .owner(orderPaySuccessEntity.getOwner())
                        .teamId(checkSettleResEntity.getTeamId())
                        .activityId(checkSettleResEntity.getActivityId())
                        .targetCount(checkSettleResEntity.getTargetCount())
                        .completeCount(checkSettleResEntity.getCompleteCount())
                        .lockCount(checkSettleResEntity.getLockCount())
                        .teamStatusEnum(checkSettleResEntity.getTeamStatusEnum())
                        .startTime(checkSettleResEntity.getStartTime())
                        .endTime(checkSettleResEntity.getEndTime())
                        .notifyConfigVO(checkSettleResEntity.getNotifyConfigVO())
                        .build())
                .orderPaySuccessEntity(orderPaySuccessEntity)
                .build();
        // 结算
        NotifyTaskEntity notifyTaskEntity = tradeRepository.settleOrder(settleOrderAggregate);

        // 拼团完成 - 进行回调
        if (notifyTaskEntity != null && scopedOrder == null) {
            log.info("拼团完成，异步执行回调任务，组队ID：{}", notifyTaskEntity.getTeamId());
            // 异步执行回调任务
            threadPoolExecutor.execute(() -> {
                Map<String, Integer> notifyResultMap = null;
                try {
                    notifyResultMap = taskService.execNotifyJob(notifyTaskEntity);
                    log.info("回调拼团完成通知完成：{}", JSON.toJSONString(notifyResultMap));
                } catch (Exception e) {
                    log.error("回调拼团完成通知失败：{}", JSON.toJSONString(notifyResultMap), e);
                    throw new AppException(e.getMessage());
                }
            });
        }

        if (scopedOrder != null) {
            return scopedResult(orderPaySuccessEntity, scopedOrder, OrderStatusEnum.COMPLETE, notifyTaskEntity != null, false);
        }
        return SettleOrderEntity.builder()
                .userId(orderPaySuccessEntity.getUserId())
                .teamId(checkSettleResEntity.getTeamId())
                .activityId(checkSettleResEntity.getActivityId())
                .outTradeNo(orderPaySuccessEntity.getOutTradeNo())
                .outTradeNoPayTime(orderPaySuccessEntity.getOutTradeNoPayTime())
                .source(orderPaySuccessEntity.getSource())
                .channel(orderPaySuccessEntity.getChannel())
                .isComplete(notifyTaskEntity != null)
                .build();
    }

    private LockOrderEntity scopedOrder(OrderPaySuccessEntity payment) {
        LockOrderEntity order = tradeRepository.findMallOrder(payment.getOwner(), payment.getOutTradeNo());
        if (order == null || !Objects.equals(payment.getUserId(), order.getUserId())) {
            throw failure(ResponseCodeEnum.E0013);
        }
        if (payment.getOutTradeNoPayTime() == null || order.getCreateTime() == null
                || payment.getOutTradeNoPayTime().before(order.getCreateTime())) {
            throw failure(ResponseCodeEnum.E0016);
        }
        if (payment.getPaidAmount() == null || order.getPayPrice().compareTo(payment.getPaidAmount()) != 0) {
            if (payment.getPaidAmount() != null) {
                tradeRepository.recordPaymentMismatch(order, payment.getOutTradeNoPayTime(), payment.getPaidAmount());
            }
            throw failure(ResponseCodeEnum.E0052);
        }
        return order;
    }

    private SettleOrderEntity confirmExistingPayment(OrderPaySuccessEntity payment, LockOrderEntity order) {
        Date existingPayTime = order.getOutTradeNoPayTime();
        if (existingPayTime != null && !existingPayTime.equals(payment.paymentTimeAtSecondPrecision())) {
            throw failure(ResponseCodeEnum.E0014);
        }
        OrderStatusEnum status = order.getOrderStatusEnum();
        if (status == OrderStatusEnum.COMPLETE) {
            return scopedResult(payment, order, status, false, false);
        }
        if (status == OrderStatusEnum.CLOSE
                || status == OrderStatusEnum.REFUND) {
            if (existingPayTime == null && !tradeRepository.recordLatePayment(order, payment.getOutTradeNoPayTime(), payment.getPaidAmount())) {
                throw failure(ResponseCodeEnum.UPDATE_ZERO);
            }
            return scopedResult(payment, order, status, false, true);
        }
        throw failure(ResponseCodeEnum.E0014);
    }

    private SettleOrderEntity scopedResult(OrderPaySuccessEntity payment, LockOrderEntity order, OrderStatusEnum status,
                                          boolean completedTeam, boolean refundRequired) {
        GroupBuyTeamEntity team = tradeRepository.getTeamById(payment.getOwner(), order.getTeamId());
        return SettleOrderEntity.builder()
                .userId(order.getUserId())
                .teamId(order.getTeamId())
                .activityId(order.getActivityId())
                .outTradeNo(order.getOutTradeNo())
                .outTradeNoPayTime(payment.getOutTradeNoPayTime())
                .isComplete(completedTeam)
                .orderStatus(status.getCode())
                .teamStatus(team == null ? null : team.getTeamStatusEnum().getStatus())
                .refundRequired(refundRequired)
                .build();
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
