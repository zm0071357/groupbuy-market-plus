package groupbuy.market.plus.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.adapter.port.ActivitySkuVerificationPort;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.VerifiedActivitySkuVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.concurrent.TimeUnit;

/** 通过运营服务复用商城 SKU 复核配置和请求处理。 */
@Component
public class ActivitySkuVerificationGateway implements ActivitySkuVerificationPort {
    private static final int MAX_RESPONSE_BYTES = 8 * 1024;
    private final OkHttpClient client;
    private final ObjectMapper mapper;
    private final HttpUrl endpoint;
    private final String token;

    /** 复用 Shop Intake 服务地址及凭证，禁止跟随重定向。 */
    public ActivitySkuVerificationGateway(OkHttpClient client, ObjectMapper mapper,
                                          @Value("${GROUPBUY_SHOP_OPS_BASE_URL:}") String opsUrl,
                                          @Value("${GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN:}") String token) {
        var builder = client.newBuilder();
        builder.interceptors().removeIf(HttpLoggingInterceptor.class::isInstance);
        builder.networkInterceptors().removeIf(HttpLoggingInterceptor.class::isInstance);
        this.client = builder.followRedirects(false).followSslRedirects(false)
                .callTimeout(5, TimeUnit.SECONDS).build();
        this.mapper = mapper;
        this.token = token;
        HttpUrl base = HttpUrl.parse(opsUrl);
        endpoint = base == null || !base.username().isEmpty() || !base.password().isEmpty()
                || base.query() != null || base.fragment() != null
                ? null : base.newBuilder().addPathSegments("internal/merchant/v1/shop-intake/activity-sku").build();
    }

    @Override
    public VerifiedActivitySkuVO verifySellableSku(ActivityOwnerVO owner, String goodsId) {
        if (endpoint == null || token.length() < 32 || !token.chars().allMatch(ch -> ch >= 33 && ch <= 126)) {
            throw unavailable();
        }
        var url = endpoint.newBuilder().addQueryParameter("merchantId", owner.getMerchantId())
                .addQueryParameter("skuId", goodsId).build();
        var request = new Request.Builder().url(url)
                .header("Authorization", "Bearer " + token).header("X-Mall-Id", owner.getMallId())
                .header("Accept", "application/json").build();
        try (var response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw unavailable();
            }
            byte[] bytes = response.peekBody(MAX_RESPONSE_BYTES + 1L).bytes();
            if (bytes.length > MAX_RESPONSE_BYTES) {
                throw unavailable();
            }
            var body = mapper.readTree(bytes);
            if (body == null || !"0000".equals(body.path("code").textValue())) {
                throw unavailable();
            }
            var data = body.path("data");
            if (data.isNull()) {
                return null;
            }
            var price = data.path("originalPrice");
            String name = data.path("name").textValue();
            if (!data.isObject() || !goodsId.equals(data.path("skuId").textValue()) || name == null || !price.isNumber()) {
                throw unavailable();
            }
            return new VerifiedActivitySkuVO(name, new BigDecimal(price.asText()));
        } catch (IOException | NumberFormatException failure) {
            throw unavailable();
        }
    }

    private static AppException unavailable() {
        var code = ResponseCodeEnum.E0060;
        return new AppException(code.getCode(), code.getInfo());
    }
}
