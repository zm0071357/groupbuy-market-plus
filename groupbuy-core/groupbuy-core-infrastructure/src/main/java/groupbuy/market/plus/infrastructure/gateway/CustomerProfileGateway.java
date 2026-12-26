package groupbuy.market.plus.infrastructure.gateway;

import groupbuy.market.plus.domain.mall.model.valobj.DeveloperCall;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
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
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** 调用商城账号信息接口，无法取得可信资料时返回空。 */
@Slf4j
@Component
public class CustomerProfileGateway implements CustomerProfilePort {

    private static final long MAX_RESPONSE_BYTES = 512 * 1024L;
    private static final Pattern TAG_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}");
    @javax.annotation.Resource
    private groupbuy.market.plus.domain.mall.adapter.port.DeveloperCallPort calls;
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
        long start = System.nanoTime();
        Instant at = Instant.now();
        var stats = new Result();
        try {
            return configuration.find(mallId)
                    .flatMap(destination -> find(destination.url(),destination.credential(),userId,stats));
        } finally {
            RequestAttributes context = RequestContextHolder.getRequestAttributes();
            String related = context == null ? null : (String)context.getAttribute("groupbuy.developer.requestId",0);
            if (calls != null) calls.publish(new DeveloperCall(mallId,"SERVICE","CUSTOMER",
                    DeveloperCall.newId(),related,false,"OK".equals(stats.code),stats.code,stats.status,
                    DeveloperCall.elapsed(start),null,null,null,null,at,null));
        }
    }

    /** 复用同一目标、认证和解析，显式测试由 OPS 记录，不混入真实调用。 */
    @Override public ProfileInspection inspect(String mallId,String userId) {
        var stats = new Result();
        var profile = configuration.find(mallId)
                .flatMap(destination -> find(destination.url(),destination.credential(),userId,stats));
        return new ProfileInspection(stats.status,stats.code,profile);
    }

    /** 仅供历史无商城归属的活动查询账号信息。 */
    @Override
    public Optional<CustomerProfile> findByUserId(String userId) {
        return find(legacyEndpoint, legacyToken, userId,new Result())
                .filter(profile -> profile.accountCreatedAt() != null && profile.completedOrderCount() != null);
    }

    private static final class Result {
        String code = "NOT_CONFIGURED";
        Integer status;
    }

    private Optional<CustomerProfile> find(HttpUrl endpoint, String token, String userId,Result stats) {
        if (endpoint == null) {
            return Optional.empty();
        }
        HttpUrl url = endpoint.newBuilder().addQueryParameter("userId", userId).build();
        Request.Builder request = new Request.Builder().url(url).header("Accept", "application/json");
        if (!token.isBlank()) {
            request.header("Authorization", "Bearer " + token);
        }
        try (Response response = client.newCall(request.build()).execute()) {
            stats.status = response.code();
            stats.code = response.isSuccessful() ? "INVALID_RESPONSE" : "HTTP_" + response.code();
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
            var result = new CustomerProfile(accountCreatedAt(payload.path("accountCreatedAt")),
                    completedOrders(payload.path("completedOrderCount")), audienceTags(payload.path("audienceTagIds")));
            if (result.accountCreatedAt() != null || result.completedOrderCount() != null || result.audienceTagIds() != null) {
                stats.code = "OK";
            }
            return Optional.of(result);
        } catch (IOException e) {
            if (stats.status == null) stats.code = e instanceof java.io.InterruptedIOException ? "TIMEOUT" : "NETWORK_ERROR";
            log.warn("商城账号信息查询不可用，异常类型：{}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
    private static Instant accountCreatedAt(JsonNode value) {
        if (!value.isTextual()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value.textValue()).toInstant();
        } catch (DateTimeParseException failure) {
            return null;
        }
    }

    private static Long completedOrders(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToLong() && value.longValue() >= 0 ? value.longValue() : null;
    }

    private static Set<String> audienceTags(JsonNode value) {
        if (!value.isArray()) {
            return null;
        }
        Set<String> tagIds = new HashSet<>();
        for (JsonNode tag : value) {
            if (!tag.isTextual() || !TAG_ID.matcher(tag.textValue()).matches()) {
                return null;
            }
            tagIds.add(tag.textValue());
        }
        return tagIds;
    }
}
