package groupbuy.ops.config;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.Properties;

/** 装配商家会话和注册验证码存储，以及有界异步发信队列。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "groupbuy.merchant.enabled", havingValue = "true")
@ComponentScan(basePackages = "groupbuy.ops", useDefaultFilters = false,
        includeFilters = @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = MerchantFeatureComponent.class),
        excludeFilters = @ComponentScan.Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class))
public class MerchantAuthConfiguration {

    @Resource(name = "merchantMailProperties")
    private MailProperties mailProperties;

    @Bean
    @ConfigurationProperties("groupbuy.merchant.smtp")
    static MailProperties merchantMailProperties() {
        return new MailProperties();
    }

    @Bean
    JavaMailSender merchantMailSender() {
        var sender = new JavaMailSenderImpl();
        sender.setHost(mailProperties.getHost());
        sender.setPort(mailProperties.getPort());
        sender.setUsername(mailProperties.getUsername());
        sender.setPassword(mailProperties.getPassword());
        sender.setDefaultEncoding(mailProperties.getDefaultEncoding().name());
        var properties = new Properties();
        properties.putAll(mailProperties.getProperties());
        sender.setJavaMailProperties(properties);
        return sender;
    }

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
