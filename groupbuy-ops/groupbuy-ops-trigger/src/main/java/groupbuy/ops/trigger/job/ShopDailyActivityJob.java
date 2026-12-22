package groupbuy.ops.trigger.job;

import groupbuy.ops.cases.activity.daily.ShopDailyCaseService;
import groupbuy.ops.domain.activity.daily.adapter.repository.ShopDailyRepository;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** 按排期和重试时间处理店铺日常拼团。 */
@Slf4j
@Component
@MerchantFeatureComponent
@ConditionalOnProperty(name = "groupbuy.shop.daily.scheduler-enabled", havingValue = "true")
public class ShopDailyActivityJob {
    private final ShopDailyRepository repository;
    private final ShopDailyCaseService service;

    public ShopDailyActivityJob(ShopDailyRepository repository, ShopDailyCaseService service) {
        this.repository = repository;
        this.service = service;
    }

    /** 多实例按活动版本竞争领取任务，失败由下一次扫描重试。 */
    @Scheduled(fixedDelayString = "${groupbuy.shop.daily.scan-delay-ms:5000}")
    public void scan() {
        for (var activity : repository.due(Instant.now(), 20)) {
            try {
                service.advance(activity);
            } catch (RuntimeException failure) {
                log.warn("日常拼团排期任务暂未完成 id={} status={} errorType={}", activity.id(), activity.status(),
                        failure.getClass().getSimpleName());
            }
        }
    }
}
