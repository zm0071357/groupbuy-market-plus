package groupbuy.market.plus.trigger.job.notify;

import groupbuy.market.plus.cases.IMallNotifyDispatchCaseService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import javax.annotation.Resource;
import java.time.Duration;

/** 分别扫描商城交易通知，历史回调和内部库存补偿继续由原任务调度。 */
@Component
@ConditionalOnProperty(name = "groupbuy.mall-notify.dispatch.enabled", havingValue = "true", matchIfMissing = true)
public class MallTradeNotifyJob {

    @Resource
    private IMallNotifyDispatchCaseService service;
    @Resource(name = "mallNotifyHttpExecutor")
    private ThreadPoolTaskExecutor httpExecutor;
    @Resource(name = "mallNotifyMqExecutor")
    private ThreadPoolTaskExecutor mqExecutor;
    @Value("${groupbuy.mall-notify.dispatch.scan-delay-ms:2000}")
    private long delayMillis;

    private final ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();

    /** 两个通道各自重复扫描，即使一方查询卡住也允许另一方继续查询。 */
    @PostConstruct
    public void start() {
        if (delayMillis <= 0) {
            throw new IllegalArgumentException("商城通知扫描间隔必须为正数");
        }
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("mall-notify-scan-");
        scheduler.initialize();
        Duration delay = Duration.ofMillis(delayMillis);
        scheduler.scheduleWithFixedDelay(this::dispatchHttp, delay);
        scheduler.scheduleWithFixedDelay(this::dispatchMq, delay);
    }

    /** 停止领取新任务，尚未发送的事件仍由数据库保留。 */
    @PreDestroy
    public void stop() {
        scheduler.shutdown();
    }

    /** 有空闲发送线程时扫描到期的 HTTPS 任务。 */
    public void dispatchHttp() {
        if (httpExecutor.getActiveCount() < httpExecutor.getMaxPoolSize()) {
            service.dispatchHttp();
        }
    }

    /** 有空闲发送线程时扫描到期的 MQ 任务。 */
    public void dispatchMq() {
        if (mqExecutor.getActiveCount() < mqExecutor.getMaxPoolSize()) {
            service.dispatchMq();
        }
    }
}
