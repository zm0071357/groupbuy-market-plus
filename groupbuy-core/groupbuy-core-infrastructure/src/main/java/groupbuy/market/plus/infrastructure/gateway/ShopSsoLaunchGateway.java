package groupbuy.market.plus.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.mall.adapter.port.ShopSsoLaunchPort;
import groupbuy.market.plus.domain.mall.model.valobj.ShopSsoLaunchVO;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.Proxy;
import java.util.Map;

/** 使用受控的内网入口转发已认证商城的工作区登录请求。 */
@Component
public class ShopSsoLaunchGateway implements ShopSsoLaunchPort {
    private static final int MAX_BODY_BYTES = 16 * 1024;
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final Map<String, Integer> BUSINESS_ERRORS = Map.of(
            "SHOP_SSO_INVALID_REQUEST", 400, "MALL_LOGIN_INVALID", 401, "SHOP_ACCESS_DENIED", 403,
            "SHOP_ONBOARDING_SUSPENDED", 403, "SHOP_AUTHORIZATION_UNAVAILABLE", 503,
            "SHOP_WORKSPACE_UNAVAILABLE", 503);

    private final OkHttpClient client;
    private final ObjectMapper mapper;
    private final HttpUrl url;
    private final String serviceToken;

    public ShopSsoLaunchGateway(OkHttpClient baseClient, ObjectMapper mapper,
                                 @Value("${GROUPBUY_SHOP_OPS_BASE_URL:}") String baseUrl,
                                 @Value("${GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN:}") String serviceToken) {
        var builder = baseClient.newBuilder();
        // 不沿用可打印请求头和响应体的客户端拦截器。
        builder.interceptors().clear();
        builder.networkInterceptors().clear();
        this.client = builder.proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).build();
        this.mapper = mapper;
        this.url = intakeUrl(baseUrl);
        this.serviceToken = serviceToken;
    }

    /** 保留工作区的业务状态及响应，链路故障统一向商城返回暂时不可用。 */
    @Override
    public ShopSsoLaunchVO.Result launch(String mallId, ShopSsoLaunchVO.Request details) {
        if (url == null || serviceToken.length() < 32
                || !serviceToken.chars().allMatch(ch -> ch >= 33 && ch <= 126)) {
            return unavailable();
        }
        try {
            var request = new Request.Builder().url(url)
                    .header("Authorization", "Bearer " + serviceToken).header("X-Mall-Id", mallId)
                    .header("Accept", "application/json")
                    .post(RequestBody.create(JSON, mapper.writeValueAsBytes(payload(details)))).build();
            try (var response = client.newCall(request).execute()) {
                var body = response.body();
                if (body == null) return unavailable();
                byte[] bytes = body.byteStream().readNBytes(MAX_BODY_BYTES + 1);
                if (bytes.length > MAX_BODY_BYTES) return unavailable();
                var root = mapper.readTree(bytes);
                if (root == null || !root.path("code").isTextual() || !root.path("info").isTextual()) {
                    return unavailable();
                }
                int status = response.code();
                String code = root.path("code").textValue();
                String info = root.path("info").textValue();
                if (status == 201 && "0000".equals(code)) {
                    var data = root.path("data");
                    if (!data.path("launchUrl").isTextual() || data.path("launchUrl").textValue().isBlank()
                            || !data.path("expiresInSeconds").isIntegralNumber()
                            || !data.path("expiresInSeconds").canConvertToInt()
                            || data.path("expiresInSeconds").asInt() != 60) {
                        return unavailable();
                    }
                    return new ShopSsoLaunchVO.Result(status, code, info,
                            new ShopSsoLaunchVO.Launch(data.path("launchUrl").textValue(), 60));
                }
                if (BUSINESS_ERRORS.getOrDefault(code, 0) == status) {
                    return new ShopSsoLaunchVO.Result(status, code, info, null);
                }
                return unavailable();
            }
        } catch (IOException | IllegalArgumentException failure) {
            return unavailable();
        }
    }

    private Object payload(ShopSsoLaunchVO.Request request) {
        var body = mapper.createObjectNode()
                .put("operatorId", request.operatorId())
                .put("mallSessionId", request.mallSessionId())
                .put("externalShopId", request.externalShopId());
        if (request.scope() != null) {
            body.put("scope", request.scope());
        }
        return body;
    }

    private static HttpUrl intakeUrl(String baseUrl) {
        HttpUrl base = HttpUrl.parse(baseUrl);
        if (base == null || !base.encodedUsername().isEmpty() || !base.encodedPassword().isEmpty()
                || base.query() != null || base.fragment() != null) {
            return null;
        }
        return base.newBuilder().addPathSegments("internal/merchant/v1/shop-sso/launches").build();
    }

    private static ShopSsoLaunchVO.Result unavailable() {
        return new ShopSsoLaunchVO.Result(503, "SHOP_WORKSPACE_UNAVAILABLE", "拼团工作区暂时不可用，请稍后重试", null);
    }
}
