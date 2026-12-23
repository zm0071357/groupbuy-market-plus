package groupbuy.market.plus.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.mall.adapter.port.MallAudienceTagQueryPort;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** 使用内部服务凭证查询运营服务的商城人群标签。 */
@Component
public class MallAudienceTagQueryGateway implements MallAudienceTagQueryPort {
    private static final int MAX_RESPONSE_BYTES = 128 * 1024;
    private final OkHttpClient client;
    private final ObjectMapper mapper;
    private final HttpUrl endpoint;
    private final String token;

    public MallAudienceTagQueryGateway(OkHttpClient client, ObjectMapper mapper,
                                      @Value("${GROUPBUY_SHOP_OPS_BASE_URL:}") String opsUrl,
                                      @Value("${GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN:}") String token) {
        var builder = client.newBuilder();
        builder.interceptors().removeIf(HttpLoggingInterceptor.class::isInstance);
        builder.networkInterceptors().removeIf(HttpLoggingInterceptor.class::isInstance);
        this.client = builder.followRedirects(false).followSslRedirects(false)
                .callTimeout(5, TimeUnit.SECONDS).build();
        this.mapper = mapper;
        this.token = token;
        this.endpoint = endpoint(opsUrl);
    }

    @Override
    public Optional<Page> find(String mallId, String keyword, String cursor, int limit) {
        if (endpoint == null || token.length() < 32 || !token.chars().allMatch(ch -> ch >= 33 && ch <= 126)) {
            return Optional.empty();
        }
        var url = endpoint.newBuilder().addQueryParameter("limit", String.valueOf(limit));
        if (keyword != null) {
            url.addQueryParameter("keyword", keyword);
        }
        if (cursor != null) {
            url.addQueryParameter("cursor", cursor);
        }
        var request = new Request.Builder().url(url.build())
                .header("Authorization", "Bearer " + token).header("X-Mall-Id", mallId)
                .header("Accept", "application/json").build();
        try (var response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                return Optional.empty();
            }
            var bytes = response.peekBody(MAX_RESPONSE_BYTES + 1L).bytes();
            if (bytes.length > MAX_RESPONSE_BYTES) {
                return Optional.empty();
            }
            var body = mapper.readTree(bytes);
            if (body == null || !"0000".equals(body.path("code").asText()) || !body.path("data").isObject()) {
                return Optional.empty();
            }
            var page = mapper.treeToValue(body.get("data"), Page.class);
            if (page.items() == null || page.items().size() > limit
                    || page.items().stream().anyMatch(tag -> tag == null || tag.tagId() == null || tag.tagName() == null
                    || tag.enabled() == null || tag.availableToShops() == null)) {
                return Optional.empty();
            }
            return Optional.of(page);
        } catch (IOException failure) {
            return Optional.empty();
        }
    }

    private static HttpUrl endpoint(String opsUrl) {
        HttpUrl base = HttpUrl.parse(opsUrl);
        if (base == null || !base.username().isEmpty() || !base.password().isEmpty()
                || base.query() != null || base.fragment() != null) {
            return null;
        }
        return base.newBuilder().addPathSegments("internal/merchant/v1/shop-intake/audience-tags").build();
    }
}
