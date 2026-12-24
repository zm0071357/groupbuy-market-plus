package groupbuy.market.plus.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** 为商城通知装配隔离的发送线程池，未入池任务继续保存在数据库。 */
@Configuration
public class MallNotifyExecutorConfig {

    /** 为 HTTPS 回调分配独立执行器。 */
    @Bean
    public ThreadPoolTaskExecutor mallNotifyHttpExecutor(@Value("${groupbuy.mall-notify.dispatch.http-threads:8}") int threads) {
        return executor(threads, "mall-notify-http-");
    }

    /** 为 MQ 投递分配独立执行器。 */
    @Bean
    public ThreadPoolTaskExecutor mallNotifyMqExecutor(@Value("${groupbuy.mall-notify.dispatch.mq-threads:4}") int threads) {
        return executor(threads, "mall-notify-mq-");
    }

    private ThreadPoolTaskExecutor executor(int threads, String namePrefix) {
        if (threads < 1) {
            throw new IllegalArgumentException("商城通知发送线程数必须为正数");
        }
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setQueueCapacity(0);
        executor.setThreadNamePrefix(namePrefix);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(25);
        return executor;
    }
}
