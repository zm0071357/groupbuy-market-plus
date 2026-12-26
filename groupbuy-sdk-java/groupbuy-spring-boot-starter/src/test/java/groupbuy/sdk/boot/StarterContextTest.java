package groupbuy.sdk.boot;

import groupbuy.sdk.client.GroupBuyClient;
import groupbuy.sdk.server.GroupBuyReceiver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

class StarterContextTest {
    private final ApplicationContextRunner app = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(GroupBuyAutoConfiguration.class));

    @Test void optInAndClientOnly() {
        app.run(c -> assertThat(c).doesNotHaveBean(GroupBuyClient.class));
        app.withPropertyValues("groupbuy.enabled=true","groupbuy.mall-id=demo",
                "groupbuy.client.api-key=test","groupbuy.client.platform-base-url=https://example.test")
                .run(c -> assertThat(c).hasSingleBean(GroupBuyClient.class).doesNotHaveBean(GroupBuyReceiver.class));
    }

    @Test void missingReceiverFailsWithTheExactEndpoint() {
        app.withPropertyValues("groupbuy.enabled=true","groupbuy.mall-id=demo","groupbuy.client.enabled=false",
                        "groupbuy.receiver.enabled=true","groupbuy.receiver.enabled-endpoints=sku-search")
                .run(c -> assertThat(c.getStartupFailure()).hasStackTraceContaining("sku-search"));
    }
}
