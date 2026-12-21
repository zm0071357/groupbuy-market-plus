package groupbuy.market.plus.domain.trade.adapter.port;

import groupbuy.market.plus.domain.trade.model.entity.NotifyTaskEntity;

import java.util.function.BiConsumer;

public interface TradePort {

    /**
     * 按任务加锁，仅发送仍待处理的通知，并在解锁前同步写回结果。
     * @param notifyTaskEntity 回调任务
     * @param recordResult 用发送结果和锁内读取的尝试次数更新任务状态
     */
    void groupBuyNotify(NotifyTaskEntity notifyTaskEntity, BiConsumer<String, Integer> recordResult);

}
