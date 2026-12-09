package groupbuy.merchant.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** 装配商家会话和注册验证码存储，以及有界异步发信队列。 */
@Configuration
public class MerchantAuthConfiguration {

    @Bean(destroyMethod = "shutdown")
    RedissonClient merchantRedis(@Value("${groupbuy.merchant.redis.address}") String address,
                                 @Value("${groupbuy.merchant.redis.username:}") String username,
                                 @Value("${groupbuy.merchant.redis.password:}") String password,
                                 @Value("${groupbuy.merchant.redis.database:0}") int database) {
        Config config = new Config();
        config.setLazyInitialization(true);
        var server = config.useSingleServer().setAddress(address).setDatabase(database);
        if (!username.isBlank()) {
            server.setUsername(username);
        }
        if (!password.isBlank()) {
            server.setPassword(password);
        }
        return Redisson.create(config);
    }

    @Bean
    ThreadPoolTaskExecutor merchantRegistrationMailExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(16);
        executor.setThreadNamePrefix("merchant-registration-mail-");
        return executor;
    }
}
