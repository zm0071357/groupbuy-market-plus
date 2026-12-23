package groupbuy.market.plus.domain.trade.service.refund;

import com.alibaba.fastjson.JSON;
import groupbuy.market.plus.domain.trade.adapter.event.OrderRefundMessage;
import groupbuy.market.plus.domain.trade.adapter.event.OrderRefundSuccessMessage;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.entity.PreRefundEntity;
import groupbuy.market.plus.domain.trade.model.entity.RefundNotifyEntity;
import groupbuy.market.plus.domain.trade.model.entity.RefundOrderEntity;
import groupbuy.market.plus.domain.trade.model.entity.RefundResEntity;
import groupbuy.market.plus.domain.trade.model.valobj.RefundStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.RefundTypeEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.model.valobj.TimedOutMallTeamVO;
import groupbuy.market.plus.domain.trade.service.refund.factory.DefaultRefundStrategyFactory;
import groupbuy.market.plus.domain.trade.service.refund.strategy.RefundService;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.types.design.framework.tree.StrategyHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
public class RefundOrderServiceImpl implements RefundOrderService {

    @Resource
    private DefaultRefundStrategyFactory defaultRefundStrategyFactory;

    @Resource
    private Map<String, RefundService> refundServiceMap;

    @Resource
    private TradeRepository tradeRepository;

    @Resource
    private MallTradeNotificationService mallTradeNotificationService;

    @Override
    public RefundResEntity refundOrder(PreRefundEntity preRefundEntity) throws Exception {
        StrategyHandler<PreRefundEntity, DefaultRefundStrategyFactory.DynamicContext, RefundResEntity> strategyHandler = defaultRefundStrategyFactory.strategyHandler();
        RefundResEntity refundResEntity = strategyHandler.apply(preRefundEntity, new DefaultRefundStrategyFactory.DynamicContext());
        log.info("用户ID：{}，外部交易单号：{}，退单结果：{}", preRefundEntity.getUserId(), preRefundEntity.getOutTradeNo(), JSON.toJSONString(refundResEntity));
        return refundResEntity;
    }

    @Override
    public void recoverTeamLockStock(OrderRefundMessage orderRefundMessage) throws Exception {
        // 根据退单类型获取对应退单服务
        RefundTypeEnum refundTypeEnum = RefundTypeEnum.valueOf(orderRefundMessage.getType());
        RefundService refundService = refundServiceMap.get(refundTypeEnum.getStrategy());
        // 恢复拼团组队库存
        refundService.recoverTeamLockStock(orderRefundMessage);
    }

    @Override
    public boolean recordRefundCompletion(OrderRefundSuccessMessage message) {
        return tradeRepository.updateRefundNoAndRefundTime(message.getUserId(), message.getPayOrderId(),
                message.getRefundOrderId(), message.getRefundTime());
    }

    @Override
    public Map<String, Integer> teamTimeoutRefund() throws Exception {
        // 获取超时的拼团ID集合
        List<String> timeoutTeamIdList = tradeRepository.getTimeoutTeamIdList();
        for (TimedOutMallTeamVO team : tradeRepository.findMallTeamsReadyForVirtualCompletion()) {
            try {
                tradeRepository.completeExpiredVirtualTeam(team.owner(), team.teamId());
            } catch (RuntimeException exception) {
                log.error("虚拟成团处理失败，组队ID：{}，等待下次扫描重试", team.teamId(), exception);
            }
        }
        // 获取超时的拼团订单集合
        List<PreRefundEntity> preRefundEntityList = new ArrayList<>();
        if (timeoutTeamIdList != null && !timeoutTeamIdList.isEmpty()) {
            preRefundEntityList = tradeRepository.getTimeoutOrderList(timeoutTeamIdList);
        }

        Integer successCount = 0;
        Integer repeatCount = 0;
        Integer failCount = 0;
        Integer skippedCount = 0;

        if (!preRefundEntityList.isEmpty()) {
            // 遍历订单集合进行退单
            for (PreRefundEntity preRefundEntity : preRefundEntityList) {
                preRefundEntity.setTimeoutRefund(true);
                // 单条退单失败不影响后续订单处理
                RefundResEntity refundResEntity;
                try {
                    refundResEntity = this.refundOrder(preRefundEntity);
                } catch (Exception e) {
                    log.error("拼团超时退单失败，用户ID：{}，外部交易单号：{}", preRefundEntity.getUserId(), preRefundEntity.getOutTradeNo(), e);
                    failCount ++;
                    continue;
                }
                if (refundResEntity.getRefundStatusEnum().equals(RefundStatusEnum.SUCCESS)) {
                    successCount ++;
                } else if (refundResEntity.getRefundStatusEnum().equals(RefundStatusEnum.REPEAT)) {
                    repeatCount ++;
                } else if (refundResEntity.getRefundStatusEnum().equals(RefundStatusEnum.SKIPPED)) {
                    skippedCount ++;
                } else {
                    failCount ++;
                }
            }
        }

        Map<String, Integer> resultMap = new HashMap<>();
        resultMap.put("size", preRefundEntityList.size());
        resultMap.put("successCount", successCount);
        resultMap.put("repeatCount", repeatCount);
        resultMap.put("failCount", failCount);
        resultMap.put("skippedCount", skippedCount);

        return resultMap;
    }

    /** 确认组队超时结果，失败终态与商城通知任务在同一事务提交。 */
    @Override
    @Transactional(timeout = 500)
    public Integer teamTimeoutFail() {
        int failedTeams = tradeRepository.failExpiredLegacyTeams();
        for (TimedOutMallTeamVO team : tradeRepository.findMallTeamsReadyToFail()) {
            Optional<List<String>> outTradeNos = tradeRepository.failTimedOutMallTeam(team.owner(), team.teamId());
            if (outTradeNos.isEmpty()) {
                continue;
            }
            // 只有实际进入失败终态的商城组队才产生整团通知。
            mallTradeNotificationService.enqueueTeamTimeout(team.owner(), team.activityId(), team.teamId(),
                    outTradeNos.get(), team.callbackUrl());
            failedTeams++;
        }
        return failedTeams;
    }

    @Override
    public TeamProgressVO getTeamProgress(String teamId) {
        return tradeRepository.getTeamProgress(teamId);
    }


}
