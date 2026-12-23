package groupbuy.market.plus.test.unit.mall;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.infrastructure.gateway.MallAudienceTagQueryGateway;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 验证商城标签查询的内部转发和失败语义。 */
public class MallAudienceTagQueryGatewayUnitTest {
    private static final String TOKEN = "internal-test-credential".repeat(2);

    @Test
    public void sendsTheMallIdentityAndQueryUsingTheInternalContract() {
        var body = """
                {"code":"0000","info":"成功","data":{"items":[{"tagId":"gold","tagName":"金卡",
                  "enabled":false,"availableToShops":true}],"nextCursor":"3"}}
                """;
        var gateway = gateway(new AtomicReference<>(body));
        var result = gateway.find("mall-a", "金卡&店铺", "2", 15).orElseThrow();

        assertEquals("gold", result.items().get(0).tagId());
        assertFalse(result.items().get(0).enabled());
        assertEquals("3", result.nextCursor());
    }

    @Test
    public void rejectsAnIncompleteOrFailedInternalResponse() {
        var body = new AtomicReference<>("""
                {"code":"0000","data":{"items":[{"tagId":"gold","tagName":"金卡","availableToShops":true}]}}
                """);
        var gateway = gateway(body);
        assertTrue(gateway.find("mall-a", "金卡&店铺", "2", 15).isEmpty());
        body.set("{\"code\":\"ERROR\"}");
        assertTrue(gateway.find("mall-a", "金卡&店铺", "2", 15).isEmpty());
    }

    private MallAudienceTagQueryGateway gateway(AtomicReference<String> responseBody) {
        var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            var request = chain.request();
            assertEquals("/internal/merchant/v1/shop-intake/audience-tags", request.url().encodedPath());
            assertEquals("mall-a", request.header("X-Mall-Id"));
            assertEquals("Bearer " + TOKEN, request.header("Authorization"));
            assertEquals("金卡&店铺", request.url().queryParameter("keyword"));
            assertEquals("2", request.url().queryParameter("cursor"));
            assertEquals("15", request.url().queryParameter("limit"));
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK")
                    .body(ResponseBody.create(MediaType.parse("application/json"), responseBody.get())).build();
        }).build();
        return new MallAudienceTagQueryGateway(client, new ObjectMapper(), "http://ops.test", TOKEN);
    }
}
