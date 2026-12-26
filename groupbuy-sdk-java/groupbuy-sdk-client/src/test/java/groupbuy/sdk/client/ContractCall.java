package groupbuy.sdk.client;

import com.fasterxml.jackson.databind.JsonNode;
import groupbuy.sdk.client.http.*;
import groupbuy.sdk.protocol.JsonCodec;
import java.io.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

final class ContractCall implements HttpTransport {
    final JsonNode sample;
    final AtomicInteger calls = new AtomicInteger();
    boolean dropFirst;
    ContractCall(String key) throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/contracts/groupbuy/v1/client/" + key + ".json")) {
            assertNotNull(input);
            sample = new com.fasterxml.jackson.databind.ObjectMapper().readTree(input);
        }
    }
    <T> T input(Class<T> type) throws IOException { return JsonCodec.decode(JsonCodec.write(sample.get("request")), type); }
    GroupBuyClient api() {
        return GroupBuyClient.builder().platformBaseUrl("https://open.example.com").mallId("1000000001")
                .apiKey("test").transport(this).writeAttempts(2).build();
    }

    @Override public HttpResponse execute(HttpRequest req) throws IOException {
        assertEquals(sample.get("method").asText(), req.getMethod());
        assertEquals("https://open.example.com" + sample.get("path").asText(), req.getUri().toString());
        if (sample.get("request").isNull()) assertNull(req.getBody());
        else {
            JsonNode actual = JsonCodec.read(req.getBody());
            if (sample.get("id").asText().equals("C05")) {
                assertEquals(4, actual.size());
                assertEquals(java.time.Instant.parse("2027-01-01T02:00:20Z"),
                        java.time.Instant.parse(actual.get("outTradeNoPayTime").asText()));
            } else if (sample.get("id").asText().equals("C08")) {
                assertEquals(java.time.Instant.parse("2027-01-01T02:30:00Z"), java.time.Instant.parse(actual.get("completedAt").asText()));
                assertEquals("SUCCEEDED", actual.get("status").asText());
            } else assertEquals(sample.get("request"), actual);
        }
        if (calls.incrementAndGet() == 1 && dropFirst) throw new IOException("断连");
        return new HttpResponse(sample.get("status").asInt(), JsonCodec.write(sample.get("response")));
    }
}
