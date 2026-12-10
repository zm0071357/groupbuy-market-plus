package groupbuy.ops.config;

import groupbuy.ops.trigger.job.ShopNotificationRetryJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 在完成商铺通知迁移及部署配置后启用补偿。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "groupbuy.ops.shop-notification-enabled", havingValue = "true")
@EnableScheduling
public class ShopNotificationConfiguration {

    /** 装配商铺邮件和商城回调的调度入口。 */
    @Bean
    public ShopNotificationRetryJob shopNotificationRetryJob() {
        return new ShopNotificationRetryJob();
    }
}
