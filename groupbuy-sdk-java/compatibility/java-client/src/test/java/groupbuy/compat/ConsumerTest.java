package groupbuy.compat;

import groupbuy.sdk.client.GroupBuyClient;
import groupbuy.sdk.client.http.HttpResponse;
import groupbuy.sdk.model.BalanceQuery;
import groupbuy.sdk.model.CustomerProfile;
import groupbuy.sdk.server.GroupBuyReceiver;
import groupbuy.sdk.server.protocol.InboundRequest;
import org.junit.jupiter.api.Test;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;

class ConsumerTest {
    @Test void consumesBothJarsWithoutSpring() throws Exception {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("org.springframework.context.ApplicationContext"));
        try (GroupBuyClient api = GroupBuyClient.builder().mallId("a").apiKey("test").platformBaseUrl("https://example.test")
                .transport(req -> new HttpResponse(200,"{\"code\":\"0000\",\"data\":{\"available\":1}}")).build()) {
            assertEquals(1L,api.getSkipBalance(new BalanceQuery("u")).getAvailable());
        }
        GroupBuyReceiver receiver = GroupBuyReceiver.builder("a").customer(q -> new CustomerProfile(null, 0L, null)).build();
        assertEquals(200,receiver.handle(new InboundRequest("GET","/customer/eligibility",
                Collections.emptyMap(),"user",new byte[0])).getStatus());
    }
}
