package groupbuy.sdk.boot;

import groupbuy.sdk.server.provider.CustomerEligibilityProvider;
import groupbuy.sdk.model.CustomerProfile;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.util.Collections;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReceiverMvcTest {
    @Configuration @EnableWebMvc static class Mvc {}

    @Test void onlyMappedHandlerReturnsDirectProfileAndRejectsBadCredential() {
        String token = "01234567890123456789012345678901";
        new WebApplicationContextRunner().withUserConfiguration(Mvc.class)
            .withConfiguration(AutoConfigurations.of(GroupBuyAutoConfiguration.class))
            .withBean(CustomerEligibilityProvider.class, () -> q -> new CustomerProfile(null, 0L, Collections.emptyList()))
            .withPropertyValues("groupbuy.enabled=true","groupbuy.mall-id=demo","groupbuy.client.enabled=false",
                    "groupbuy.receiver.enabled=true","groupbuy.receiver.path-prefix=/partner/v1.0",
                    "groupbuy.receiver.enabled-endpoints=customer-eligibility",
                    "groupbuy.receiver.global-bearer=true","groupbuy.receiver.credentials.customer-eligibility="+token)
            .run(c -> {
                org.springframework.test.web.servlet.MockMvc mvc = MockMvcBuilders.webAppContextSetup(c).build();
                String path = "/partner/v1.0/customer/eligibility";
                mvc.perform(get(path).param("userId","bob")).andExpect(status().isUnauthorized());
                mvc.perform(get(path).param("userId","bob").header("Authorization","Bearer "+token))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.completedOrderCount").value(0))
                        .andExpect(jsonPath("$.data").doesNotExist());
                mvc.perform(post("/partner/v1.0/trade/notify")).andExpect(status().isNotFound());
            });
    }
}
