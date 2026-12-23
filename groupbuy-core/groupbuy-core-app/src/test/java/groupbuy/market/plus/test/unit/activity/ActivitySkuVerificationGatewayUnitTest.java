package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.gateway.ActivitySkuVerificationGateway;
import groupbuy.market.plus.types.exception.AppException;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

/** 核对商城和店铺范围、复核价格以及临时失败的内部协议。 */
public class ActivitySkuVerificationGatewayUnitTest {
    private static final String TOKEN = "test-internal-service-credential";
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "青禾/一店");

    @Test
    public void readsVerifiedPriceForTheAuthenticatedMallAndShop() {
        var gateway = gateway(200, """
                {"code":"0000","data":{"skuId":"TEA-001","name":"绿茶","originalPrice":105.25}}
                """);

        var sku = gateway.verifySellableSku(OWNER, "TEA-001");
        assertEquals("绿茶", sku.name());
        assertEquals(new BigDecimal("105.25"), sku.originalPrice());
    }

    @Test
    public void distinguishesUnavailableCatalogFromAnUnsellableSku() {
        var unsellable = gateway(200, """
                {"code":"0000","data":null}
                """);
        var unavailable = gateway(503, """
                {"code":"SHOP_SKU_SERVICE_UNAVAILABLE","data":null}
                """);
        var mismatched = gateway(200, """
                {"code":"0000","data":{"skuId":"TEA-002","name":"绿茶","originalPrice":105.25}}
                """);

        assertNull(unsellable.verifySellableSku(OWNER, "TEA-001"));
        assertEquals("E0060", assertThrows(AppException.class,
                () -> unavailable.verifySellableSku(OWNER, "TEA-001")).getCode());
        assertEquals("E0060", assertThrows(AppException.class,
                () -> mismatched.verifySellableSku(OWNER, "TEA-001")).getCode());
    }

    private ActivitySkuVerificationGateway gateway(int status, String responseBody) {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            var request = chain.request();
            assertEquals("/internal/merchant/v1/shop-intake/activity-sku", request.url().encodedPath());
            assertEquals("mall-a", request.header("X-Mall-Id"));
            assertEquals("Bearer " + TOKEN, request.header("Authorization"));
            assertEquals("青禾/一店", request.url().queryParameter("merchantId"));
            assertEquals("TEA-001", request.url().queryParameter("skuId"));
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status)
                    .message(Integer.toString(status))
                    .body(ResponseBody.create(MediaType.parse("application/json"), responseBody)).build();
        }).build();
        return new ActivitySkuVerificationGateway(client, new ObjectMapper(), "http://ops.test", TOKEN);
    }
}
