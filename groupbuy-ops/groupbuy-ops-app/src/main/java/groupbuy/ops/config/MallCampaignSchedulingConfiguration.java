package groupbuy.ops.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 商家平台启用后，定时处理大促开场和结束。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "groupbuy.merchant.enabled", havingValue = "true")
@EnableScheduling
public class MallCampaignSchedulingConfiguration {}
