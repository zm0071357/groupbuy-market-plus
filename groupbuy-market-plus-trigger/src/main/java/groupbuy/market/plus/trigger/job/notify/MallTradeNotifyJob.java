package groupbuy.market.plus.trigger.job.notify;

import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.trigger.job.AbstractNotifyJob;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

/** 定时投递商城交易通知，历史回调和内部 MQ 继续由原任务调度。 */
@Component
public class MallTradeNotifyJob extends AbstractNotifyJob {

    @Resource
    private MallTradeNotificationService service;

    /** 扫描待发送和待重试的商城通知。 */
    @Scheduled(cron = "0/10 * * * * ?")
    public void exec() {
        execNotifyJob("mall_trade_notify_job_lock", "商城交易回调通知", service::dispatchPending);
    }
}
