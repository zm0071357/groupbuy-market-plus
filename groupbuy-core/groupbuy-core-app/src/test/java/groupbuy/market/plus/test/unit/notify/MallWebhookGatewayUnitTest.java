package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.domain.mall.adapter.repository.WebhookKeyRepository;
import groupbuy.market.plus.infrastructure.gateway.MallWebhookGateway;
import groupbuy.market.plus.infrastructure.gateway.WebhookKeyCipher;
import groupbuy.market.plus.infrastructure.adapter.repository.WebhookKeyRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.WebhookKeyDao;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class MallWebhookGatewayUnitTest {

    @Test
    public void signsExactBodyWithRegisteredMallsOwnKey() throws Exception {
        byte[] keyA = new byte[32];
        byte[] keyB = new byte[32];
        Arrays.fill(keyA, (byte) 1);
        Arrays.fill(keyB, (byte) 2);
        String keys = "{\"mall-a\":\"" + Base64.getEncoder().encodeToString(keyA)
                + "\",\"mall-b\":\"" + Base64.getEncoder().encodeToString(keyB) + "\"}";
        AtomicReference<Request> captured = new AtomicReference<>();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            captured.set(chain.request());
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(MediaType.parse("text/plain"), " success ")).build();
        }).build();
        MallWebhookGateway gateway = new MallWebhookGateway(client, new WebhookKeyRepositoryImpl(
                mock(WebhookKeyDao.class), new WebhookKeyCipher("", keys)), "");
        String payload = "{\"eventId\":\"E1\",\"name\":\"拼团\"}";
        assertTrue(gateway.send("mall-b", "E1", "https://mall-b.example/notify", payload));

        Request request = captured.get();
        assertTrue(request.body().isOneShot());
        assertEquals(payload.getBytes(StandardCharsets.UTF_8).length, request.body().contentLength());
        Buffer body = new Buffer();
        request.body().writeTo(body);
        assertEquals(payload, body.readUtf8());
        assertEquals("E1", request.header("X-GroupBuy-Event-Id"));
        String serialized = request.header("X-GroupBuy-Timestamp") + "\n" + payload;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(keyB, "HmacSHA256"));
        assertEquals(HexFormat.of().formatHex(mac.doFinal(serialized.getBytes(StandardCharsets.UTF_8))),
                request.header("X-GroupBuy-Signature"));

        mac.init(new SecretKeySpec(keyA, "HmacSHA256"));
        assertNotEquals(HexFormat.of().formatHex(mac.doFinal(serialized.getBytes(StandardCharsets.UTF_8))),
                request.header("X-GroupBuy-Signature"));
        assertFalse(gateway.send("mall-b", "E2", "http://mall-b.example/notify", payload));
        assertEquals("E1", captured.get().header("X-GroupBuy-Event-Id"));
    }

    @Test
    public void unapprovedPrivateDnsAnswerIsRejectedBeforeConnection() {
        OkHttpClient client = new OkHttpClient.Builder()
                .dns(hostName -> List.of(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}))).build();
        String keys = "{\"mall-a\":\"" + Base64.getEncoder().encodeToString(new byte[32]) + "\"}";
        MallWebhookGateway gateway = new MallWebhookGateway(client, new WebhookKeyRepositoryImpl(
                mock(WebhookKeyDao.class), new WebhookKeyCipher("", keys)), "");
        assertFalse(gateway.send("mall-a", "E1", "https://private.example/notify", "{}"));
    }

    @Test
    public void retrySignsSameEventWithNewlyActivatedKeyAndReadFailureStopsSending() throws Exception {
        var keys = mock(WebhookKeyRepository.class);
        byte[] oldKey = new byte[32];
        byte[] newKey = new byte[32];
        Arrays.fill(newKey, (byte) 7);
        when(keys.signingKey("mall-a")).thenReturn(oldKey, newKey).thenThrow(new IllegalStateException());
        var sent = new java.util.ArrayList<Request>();
        var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            sent.add(chain.request());
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(sent.size() == 1 ? 503 : 200).message("test")
                    .body(ResponseBody.create(MediaType.parse("text/plain"), "success")).build();
        }).build();
        var gateway = new MallWebhookGateway(client, keys, "");
        String url = "https://mall-a.example/notify";
        assertFalse(gateway.send("mall-a", "event-1", url, "{}"));
        assertTrue(gateway.send("mall-a", "event-1", url, "{}"));
        assertFalse(gateway.send("mall-a", "event-1", url, "{}"));
        assertEquals(2, sent.size());
        for (int index = 0; index < sent.size(); index++) {
            var request = sent.get(index);
            assertEquals("event-1", request.header("X-GroupBuy-Event-Id"));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(index == 0 ? oldKey : newKey, "HmacSHA256"));
            byte[] input = (request.header("X-GroupBuy-Timestamp") + "\n{}").getBytes(StandardCharsets.UTF_8);
            assertEquals(HexFormat.of().formatHex(mac.doFinal(input)), request.header("X-GroupBuy-Signature"));
        }
    }
}
