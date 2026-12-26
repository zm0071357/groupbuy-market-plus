package groupbuy.sdk.boot;

import groupbuy.sdk.client.GroupBuyClient;
import groupbuy.sdk.client.http.HttpTransport;
import groupbuy.sdk.observe.SdkObserver;
import groupbuy.sdk.protocol.Checks;
import groupbuy.sdk.server.GroupBuyReceiver;
import groupbuy.sdk.server.notify.TradeNotificationHandler;
import groupbuy.sdk.server.notify.SimulationHandler;
import groupbuy.sdk.server.protocol.Endpoint;
import groupbuy.sdk.server.provider.*;
import groupbuy.sdk.server.security.WebhookKeyProvider;
import groupbuy.sdk.server.security.WebhookVerifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import java.time.Clock;
import java.util.*;

/** 无远程启动依赖，按进程显式选择客户端和商城接口。 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "groupbuy", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(GroupBuyProperties.class)
@Import(ReceiverMvcConfiguration.class)
public class GroupBuyAutoConfiguration {
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "groupbuy.client", name = "enabled", havingValue = "true", matchIfMissing = true)
    GroupBuyClient groupBuyClient(GroupBuyProperties properties, ObjectProvider<HttpTransport> transport,
                                  ObjectProvider<SdkObserver> observer) {
        GroupBuyProperties.Client c = properties.getClient();
        GroupBuyClient.Builder client = GroupBuyClient.builder().mallId(properties.getMallId())
                .platformBaseUrl(c.getPlatformBaseUrl()).apiKey(c.getApiKey())
                .readAttempts(c.getReadAttempts()).writeAttempts(c.getWriteAttempts()).budgetMillis(c.getBudgetMillis());
        transport.ifAvailable(client::transport);
        observer.ifAvailable(client::observer);
        String callback = c.getCallbackUrl();
        String base = properties.getReceiver().getPublicBaseUrl();
        if (callback != null) client.callbackUrl(callback);
        else if (base != null) client.callbackUrl(Checks.https(base, 2048, true) + Endpoint.NOTIFY.getPath());
        return client.build();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "groupbuy.receiver", name = "enabled", havingValue = "true")
    GroupBuyReceiver groupBuyReceiver(GroupBuyProperties properties, ObjectProvider<AuthorizationProvider> auth,
            ObjectProvider<ShopDirectoryProvider> directory, ObjectProvider<SkuProvider> sku,
            ObjectProvider<CustomerEligibilityProvider> customer, ObjectProvider<TradeNotificationHandler> notifications,
            ObjectProvider<SimulationHandler> simulations,
            ObjectProvider<WebhookKeyProvider> keys, ObjectProvider<Clock> clocks) {
        GroupBuyProperties.Receiver r = properties.getReceiver();
        GroupBuyReceiver.Builder receiver = GroupBuyReceiver.builder(properties.getMallId());
        Set<Endpoint> active = EnumSet.noneOf(Endpoint.class);
        r.getPaths().keySet().forEach(Endpoint::named);
        r.getCredentials().keySet().forEach(Endpoint::named);
        r.getBearerEnabled().keySet().forEach(Endpoint::named);
        for (String key : r.getEnabledEndpoints()) {
            Endpoint endpoint = Endpoint.named(key);
            Checks.require(active.add(endpoint), "enabled-endpoints 重复项 " + key);
            receiver.path(endpoint, r.getPaths().getOrDefault(key, endpoint.getPath()));
            if (endpoint != Endpoint.NOTIFY && endpoint != Endpoint.SIMULATION && (r.isGlobalBearer() || Boolean.TRUE.equals(r.getBearerEnabled().get(key)))) {
                receiver.bearer(endpoint, r.getCredentials().get(key));
            }
            switch (endpoint) {
                case AUTH: receiver.authorization(auth.getIfAvailable()); break;
                case PROFILE: receiver.shops(directory.getIfAvailable()); break;
                case SEARCH: case VERIFY: receiver.sku(sku.getIfAvailable()); break;
                case CUSTOMER: receiver.customer(customer.getIfAvailable()); break;
                case SIMULATION:
                    SimulationHandler simulation = simulations.getIfAvailable();
                    Checks.require(simulation != null, "trade-test 必须提供隔离的测试处理器");
                    GroupBuyProperties.Webhook testConfig = r.getWebhook();
                    receiver.simulations(simulation, new WebhookVerifier(
                            keys.getIfAvailable(() -> testConfig::getVerificationKeys),
                            clocks.getIfAvailable(Clock::systemUTC), testConfig.getMaxClockSkewSeconds()));
                    break;
                case NOTIFY:
                    GroupBuyProperties.Webhook webhook = r.getWebhook();
                    WebhookKeyProvider source = keys.getIfAvailable(() -> webhook::getVerificationKeys);
                    TradeNotificationHandler handler = notifications.getIfAvailable();
                    Checks.require(handler != null, "trade-notify 处理器");
                    receiver.notifications(handler, new WebhookVerifier(source, clocks.getIfAvailable(Clock::systemUTC),
                            webhook.getMaxClockSkewSeconds()));
                    break;
                default: throw new IllegalArgumentException("未知商城服务");
            }
        }
        return receiver.only(active).build();
    }
}
