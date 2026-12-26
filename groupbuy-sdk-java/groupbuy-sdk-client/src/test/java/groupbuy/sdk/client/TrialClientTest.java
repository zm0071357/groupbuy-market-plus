package groupbuy.sdk.client;

import groupbuy.sdk.client.http.*;
import groupbuy.sdk.error.GroupBuyException;
import groupbuy.sdk.model.TrialRequest;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class TrialClientTest {
    static final TrialRequest QUERY = TrialRequest.builder().merchantId("清和/店+1").userId("u").goodsId("sku").build();
    static GroupBuyClient client(HttpTransport http) {
        return GroupBuyClient.builder().mallId("mall-a").apiKey("demo-test").platformBaseUrl("https://example.test/base")
                .transport(http).build();
    }

    @Test void preservesIdentityAndRetriesOnlyTransportErrors() {
        AtomicInteger calls = new AtomicInteger();
        GroupBuyClient api = client(request -> {
            assertEquals("https://example.test/base/index/calc", request.getUri().toString());
            assertEquals("Bearer demo-test", request.getAuthorization());
            assertFalse(request.toString().contains("demo-test"));
            assertTrue(new String(request.getBody(), StandardCharsets.UTF_8).contains("清和/店+1"));
            if (calls.incrementAndGet() == 1) return new HttpResponse(503, "");
            return new HttpResponse(200, "{\"code\":\"0000\",\"data\":{\"activityId\":9,\"newField\":1,\"teamList\":[],\"goods\":{\"payPrice\":89.00}}}");
        });
        assertEquals("89.00", api.trial(QUERY).getGoods().getPayPrice().toPlainString());
        assertEquals(2, calls.get());
    }

    @Test void rejectsBusinessFailureWithoutRetryingOrLeakingBody() {
        AtomicInteger calls = new AtomicInteger();
        GroupBuyException error = assertThrows(GroupBuyException.class, () -> client(request -> {
            calls.incrementAndGet();
            return new HttpResponse(200, "{\"code\":\"E0058\",\"info\":\"private text\"}");
        }).trial(QUERY));
        assertEquals("E0058", error.getCode());
        assertFalse(error.toString().contains("private text"));
        assertEquals(1, calls.get());
        assertThrows(IllegalArgumentException.class, () -> GroupBuyClient.builder()
                .mallId("a").apiKey("test").platformBaseUrl("http://bad.test").build());
    }
}
