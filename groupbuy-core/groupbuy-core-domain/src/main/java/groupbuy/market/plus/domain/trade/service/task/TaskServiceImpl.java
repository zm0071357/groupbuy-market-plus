package groupbuy.market.plus.domain.trade.service.task;

import groupbuy.market.plus.domain.trade.adapter.port.TradePort;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.entity.NotifyTaskEntity;
import groupbuy.market.plus.domain.trade.model.valobj.NofifyStatusEnum;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.*;

@Slf4j
@Service
public class TaskServiceImpl implements TaskService {

    @Resource
    private TradeRepository tradeRepository;

    @Resource
    private TradePort tradePort;

    @Override
    public Map<String, Integer> execTeamSuccessNotifyJob() throws Exception {
        // 查询拼团完成回调通知任务集合
        List<NotifyTaskEntity> notifyTaskEntityList = tradeRepository.getUnNotifyTeamSuccessTask();
        return start(notifyTaskEntityList);
    }

    @Override
    public Map<String, Integer> execOrderRefundNotifyJob() throws Exception {
        // 查询退单回调通知任务集合
        List<NotifyTaskEntity> notifyTaskEntityList = tradeRepository.getUnNotifyOrderRefundTask();
        return start(notifyTaskEntityList);
    }

    @Override
    public Map<String, Integer> execHeaderRefundNotifyJob() throws Exception {
        // 查询团长退单补偿回调通知任务集合
        List<NotifyTaskEntity> notifyTaskEntityList = tradeRepository.getUnNotifyHeaderRefundTask();
        return start(notifyTaskEntityList);
    }

    @Override
    public Map<String, Integer> execNotifyJob(NotifyTaskEntity notifyTaskEntity) throws Exception {
        return start(Collections.singletonList(notifyTaskEntity));
    }

    /**
     * 执行回调任务
     * @param notifyTaskEntityList 回调任务列表
     * @return
     */
    private Map<String, Integer> start(List<NotifyTaskEntity> notifyTaskEntityList) throws Exception {
        if (notifyTaskEntityList == null) {
            log.info("暂无需要执行的回调任务");
            return null;
        }
        Map<String, Integer> resultMap = new HashMap<>();
        resultMap.put("size", notifyTaskEntityList.size());
        resultMap.put("successCount", 0);
        resultMap.put("failCount", 0);
        resultMap.put("retryCount", 0);
        for (NotifyTaskEntity notifyTaskEntity : notifyTaskEntityList) {
            // 回调状态按任务ID更新、按任务ID加锁，缺少任务ID时无法正确更新状态，跳过避免无限重复回调
            if (StringUtils.isBlank(notifyTaskEntity.getTaskId())) {
                log.error("回调任务缺少任务ID，跳过执行，组队ID：{}", notifyTaskEntity.getTeamId());
                continue;
            }
            log.info("开始执行回调任务，组队ID：{}，任务ID：{}", notifyTaskEntity.getTeamId(), notifyTaskEntity.getTaskId());
            tradePort.groupBuyNotify(notifyTaskEntity, (status, notifyCount) ->
                    recordNotifyResult(notifyTaskEntity.getTaskId(), status, notifyCount, resultMap));
        }
        return resultMap;
    }

    private void recordNotifyResult(String taskId, String status, int notifyCount, Map<String, Integer> resultMap) {
        if (NofifyStatusEnum.NULL.getStatus().equals(status)) {
            return;
        }
        if (NofifyStatusEnum.SUCCESS.getStatus().equals(status)) {
            if (tradeRepository.updateNotifyTaskSuccess(taskId) == 1) {
                resultMap.merge("successCount", 1, Integer::sum);
                log.info("回调任务执行成功，任务ID：{}", taskId);
            }
        } else if (notifyCount < 5) {
            if (tradeRepository.updateNotifyTaskRetry(taskId) == 1) {
                resultMap.merge("retryCount", 1, Integer::sum);
                log.info("回调任务执行失败，可重试，任务ID：{}", taskId);
            }
        } else if (tradeRepository.updateNotifyTaskFail(taskId) == 1) {
            resultMap.merge("failCount", 1, Integer::sum);
            log.info("回调任务执行失败，不可重试，任务ID：{}", taskId);
        }
    }

}
