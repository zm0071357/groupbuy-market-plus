package groupbuy.market.plus.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.logging.HttpLoggingInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** 调用商城账号信息接口，无法取得可信资料时返回空。 */
@Slf4j
@Component
public class CustomerProfileGateway implements CustomerProfilePort {

    private static final long MAX_RESPONSE_BYTES = 4096;
    private final OkHttpClient client;
    private final ObjectMapper objectMapper;
    private final CustomerProfileConfigurationReader configuration;
    private final HttpUrl legacyEndpoint;
    private final String legacyToken;

    /** 沿用现有连接池，资格查询总超时为 2 秒。 */
    public CustomerProfileGateway(OkHttpClient client, ObjectMapper objectMapper,
                                  CustomerProfileConfigurationReader configuration,
                                  @Value("${groupbuy.customer-profile.url:${GROUPBUY_CUSTOMER_PROFILE_URL:}}") String url,
                                  @Value("${groupbuy.customer-profile.token:${GROUPBUY_CUSTOMER_PROFILE_TOKEN:}}") String token) {
        OkHttpClient.Builder builder = client.newBuilder();
        // 资格查询携带凭证和用户编号，禁用继承的请求日志。
        builder.interceptors().removeIf(HttpLoggingInterceptor.class::isInstance);
        builder.networkInterceptors().removeIf(HttpLoggingInterceptor.class::isInstance);
        this.client = builder.callTimeout(2, TimeUnit.SECONDS)
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
        this.objectMapper = objectMapper;
        this.configuration = configuration;
        this.legacyEndpoint = HttpUrl.parse(url);
        this.legacyToken = token;
    }

    /** 资格查询使用对应商城配置，商城配置不可用时拒绝查询。 */
    @Override
    public Optional<CustomerProfile> findByMallIdAndUserId(String mallId, String userId) {
        return configuration.find(mallId)
                .flatMap(destination -> find(destination.url(), destination.credential(), userId));
    }

    /** 仅供历史无商城归属的活动查询账号信息。 */
    @Override
    public Optional<CustomerProfile> findByUserId(String userId) {
        return find(legacyEndpoint, legacyToken, userId);
    }

    private Optional<CustomerProfile> find(HttpUrl endpoint, String token, String userId) {
        if (endpoint == null) {
            return Optional.empty();
        }
        HttpUrl url = endpoint.newBuilder().addQueryParameter("userId", userId).build();
        Request.Builder request = new Request.Builder().url(url).header("Accept", "application/json");
        if (!token.isBlank()) {
            request.header("Authorization", "Bearer " + token);
        }
        try (Response response = client.newCall(request.build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                log.warn("商城账号信息查询失败，状态码：{}", response.code());
                return Optional.empty();
            }
            byte[] body = response.peekBody(MAX_RESPONSE_BYTES + 1).bytes();
            if (body.length > MAX_RESPONSE_BYTES) {
                return Optional.empty();
            }
            JsonNode payload = objectMapper.readTree(body);
            if (payload == null || !payload.isObject()) {
                return Optional.empty();
            }
            JsonNode createdAt = payload.path("accountCreatedAt");
            JsonNode completedOrders = payload.path("completedOrderCount");
            if (!createdAt.isTextual() || !completedOrders.isIntegralNumber()
                    || !completedOrders.canConvertToLong() || completedOrders.longValue() < 0) {
                return Optional.empty();
            }
            Instant accountCreatedAt = OffsetDateTime.parse(createdAt.textValue()).toInstant();
            return Optional.of(new CustomerProfile(accountCreatedAt, completedOrders.longValue()));
        } catch (IOException | DateTimeParseException e) {
            log.warn("商城账号信息查询不可用，异常类型：{}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
