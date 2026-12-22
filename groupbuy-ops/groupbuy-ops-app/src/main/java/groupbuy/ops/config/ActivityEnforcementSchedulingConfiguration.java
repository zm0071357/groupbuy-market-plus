package groupbuy.ops.config;

import groupbuy.ops.cases.activity.enforcement.ActivityEnforcementCaseService;
import groupbuy.ops.trigger.job.ActivityEnforcementRetryJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 平台已作出的违规处置在商城功能关闭时仍能确认和补偿。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "groupbuy.ops.activity-enforcement.retry-enabled", havingValue = "true", matchIfMissing = true)
@EnableScheduling
public class ActivityEnforcementSchedulingConfiguration {
    @Bean
    public ActivityEnforcementRetryJob activityEnforcementRetryJob(ActivityEnforcementCaseService service) {
        return new ActivityEnforcementRetryJob(service);
    }
}
