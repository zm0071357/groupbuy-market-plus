package groupbuy.ops.config;

import groupbuy.ops.trigger.job.OpsLogoutRetryJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 在部署方配置运营退出密钥后启用会话退出补偿。 */
@Configuration(proxyBeanMethods = false)
@Conditional(OpsLogoutSchedulingConfiguration.EncryptionKeyConfigured.class)
@ConditionalOnProperty(name = "groupbuy.ops.logout.retry-enabled", havingValue = "true", matchIfMissing = true)
@EnableScheduling
public class OpsLogoutSchedulingConfiguration {

    /** 装配负责补偿退出及审计失败的调度入口。 */
    @Bean
    public OpsLogoutRetryJob opsLogoutRetryJob() {
        return new OpsLogoutRetryJob();
    }

    static class EncryptionKeyConfigured implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return !context.getEnvironment().getProperty("groupbuy.ops.logout.encryption-key", "").isBlank();
        }
    }
}
