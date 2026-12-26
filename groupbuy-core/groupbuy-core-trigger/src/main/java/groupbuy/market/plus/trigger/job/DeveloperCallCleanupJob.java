package groupbuy.market.plus.trigger.job;

import groupbuy.market.plus.domain.mall.adapter.port.DeveloperCallPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 仅清理诊断元数据，绝不清理订单和通知任务。 */
@Component
@Slf4j
public class DeveloperCallCleanupJob {
    private final DeveloperCallPort records;
    public DeveloperCallCleanupJob(DeveloperCallPort records) { this.records=records; }

    @Scheduled(initialDelay=300000,fixedDelay=300000)
    public void cleanup() {
        try {
            int count = records.purgeExpired();
            if (count > 0) log.info("开发者日志清理完成 rows={}",count);
        } catch (RuntimeException ex) {
            log.warn("开发者日志清理失败，下轮重试 reason={}",ex.getClass().getSimpleName());
        }
    }
}
