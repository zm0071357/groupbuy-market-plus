package groupbuy.ops.infrastructure.configuration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.configuration.CoreConfigurationPort;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSink;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** 以部署配置的服务端凭证调用拼团核心管理接口。 */
@Component
public class HttpCoreConfigurationAdapter implements CoreConfigurationPort {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final String MALLS_PATH = "admin/group-buy/malls";
    private static final String DCC_PATH = "admin/group-buy/dcc/config";

    private final ObjectMapper mapper;
    private final HttpUrl baseUrl;
    private final String token;
    private final OkHttpClient http;

    public HttpCoreConfigurationAdapter(ObjectMapper mapper,
                                        @Value("${groupbuy.ops.core.base-url:}") String baseUrl,
                                        @Value("${groupbuy.ops.core.admin-token:}") String token) {
        this.mapper = mapper;
        this.baseUrl = configuredUrl(baseUrl);
        this.token = token;
        this.http = new OkHttpClient.Builder()
                .proxy(Proxy.NO_PROXY)
                .connectTimeout(Duration.ofSeconds(2))
                .readTimeout(Duration.ofSeconds(4))
                .writeTimeout(Duration.ofSeconds(4))
                .callTimeout(Duration.ofSeconds(6))
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .build();
    }

    @Override
    public List<Mall> listMalls(String afterMallId, int limit) {
        HttpUrl url = endpoint(MALLS_PATH).addQueryParameter("afterMallId", afterMallId)
                .addQueryParameter("limit", Integer.toString(limit)).build();
        return readList(exchange("GET", url, null), Mall.class);
    }

    @Override
    public Credential registerMall(String mallId, String name, String callbackUrl) {
        JsonNode data = exchange("POST", endpoint(MALLS_PATH).build(),
                Map.of("mallId", mallId, "name", name, "callbackUrl", callbackUrl));
        return credential(data, mallId);
    }

    @Override
    public Credential registerMallApplication(String registrationId, String mallId, String name, String callbackUrl) {
        HttpUrl url = endpoint(MALLS_PATH).addPathSegment("onboarding").addPathSegment(registrationId).build();
        JsonNode data = exchange("PUT", url, Map.of("mallId", mallId, "name", name, "callbackUrl", callbackUrl));
        if (data != null && mallId.equals(data.path("mallId").asText()) && data.path("token").isNull()) {
            return new Credential(mallId, null);
        }
        return credential(data, mallId);
    }

    @Override
    public void updateMallProfile(String mallId, String name, String callbackUrl) {
        HttpUrl url = endpoint(MALLS_PATH).addPathSegment(mallId).addPathSegment("profile").build();
        exchange("PUT", url, Map.of("name", name, "callbackUrl", callbackUrl));
    }

    @Override
    public void setMallEnabled(String mallId, boolean enabled) {
        HttpUrl url = endpoint(MALLS_PATH).addPathSegment(mallId).addPathSegment("enabled").build();
        exchange("PUT", url, Map.of("enabled", enabled));
    }

    @Override
    public Credential rotateMallCredential(String mallId) {
        HttpUrl url = endpoint(MALLS_PATH).addPathSegment(mallId).addPathSegment("rotate-credential").build();
        return credential(exchange("POST", url, null), mallId);
    }

    @Override
    public List<Parameter> listParameters() {
        return readList(exchange("GET", endpoint(DCC_PATH).build(), null), Parameter.class);
    }

    @Override
    public Parameter updateParameter(String key, String value) {
        HttpUrl url = endpoint(DCC_PATH).addPathSegment(key).build();
        JsonNode data = exchange("PUT", url, Map.of("value", value));
        if (data == null || !key.equals(data.path("key").asText()) || !data.path("value").isTextual()) {
            throw upstreamFailure(true);
        }
        return new Parameter(key, data.get("value").textValue());
    }

    private Credential credential(JsonNode data, String mallId) {
        if (data == null || !mallId.equals(data.path("mallId").asText()) || !data.path("token").isTextual()
                || data.get("token").textValue().isBlank()) {
            throw upstreamFailure(true);
        }
        return new Credential(mallId, data.get("token").textValue());
    }

    private JsonNode exchange(String method, HttpUrl url, Object payload) {
        boolean write = !"GET".equals(method);
        RequestBody body = write ? requestBody(payload) : null;
        Request request = new Request.Builder().url(url).method(method, body)
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .build();

        try (Response response = http.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw mapHttpError(response.code(), write);
            }
            ResponseBody responseBody = response.body();
            if (responseBody == null) {
                throw upstreamFailure(write);
            }
            JsonNode envelope = mapper.readTree(responseBody.byteStream());
            if (envelope == null || !envelope.path("code").isTextual()) {
                throw upstreamFailure(write);
            }
            if (!"0000".equals(envelope.get("code").textValue())) {
                throw mapCoreError(envelope.get("code").textValue(), write);
            }
            return envelope.get("data");
        } catch (IOException failure) {
            // 连接异常时核心服务可能已经完成写入，避免把未知结果当成普通失败。
            throw upstreamFailure(write);
        }
    }

    private RequestBody requestBody(Object payload) {
        final byte[] serialized;
        try {
            serialized = payload == null ? new byte[0] : mapper.writeValueAsBytes(payload);
        } catch (IOException failure) {
            throw new OpsException(OpsError.INTERNAL_ERROR);
        }
        // 即使上游返回可重试的响应头，客户端也不得自动重发管理写入。
        return new RequestBody() {
            @Override
            public MediaType contentType() {
                return JSON;
            }

            @Override
            public long contentLength() {
                return serialized.length;
            }

            @Override
            public boolean isOneShot() {
                return true;
            }

            @Override
            public void writeTo(BufferedSink sink) throws IOException {
                sink.write(serialized);
            }
        };
    }

    private <T> List<T> readList(JsonNode data, Class<T> type) {
        if (data == null || !data.isArray()) {
            throw upstreamFailure(false);
        }
        try {
            List<T> rows = mapper.convertValue(data, mapper.getTypeFactory().constructCollectionType(List.class, type));
            return List.copyOf(rows);
        } catch (IllegalArgumentException | NullPointerException failure) {
            throw upstreamFailure(false);
        }
    }

    private HttpUrl.Builder endpoint(String path) {
        if (baseUrl == null || token == null || token.length() < 32
                || token.chars().anyMatch(character -> character < 33 || character > 126)) {
            throw upstreamFailure(false);
        }
        return baseUrl.newBuilder().addPathSegments(path);
    }

    private static HttpUrl configuredUrl(String value) {
        HttpUrl url = value == null ? null : HttpUrl.parse(value);
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()
                || url.query() != null || url.fragment() != null) {
            return null;
        }
        return url;
    }

    private OpsException mapHttpError(int status, boolean write) {
        return switch (status) {
            case 400 -> new OpsException(OpsError.INVALID_PARAMETER);
            case 404 -> new OpsException(OpsError.NOT_FOUND);
            case 409 -> new OpsException(OpsError.CONFLICT);
            case 401, 403 -> upstreamFailure(false);
            default -> upstreamFailure(write);
        };
    }

    private OpsException mapCoreError(String code, boolean write) {
        return switch (code) {
            case "0002" -> new OpsException(OpsError.INVALID_PARAMETER);
            case "0003" -> new OpsException(OpsError.CONFLICT, "商城标识已登记");
            case "0004" -> new OpsException(OpsError.NOT_FOUND);
            case "E0043" -> upstreamFailure(false);
            case "E0054" -> new OpsException(OpsError.MALL_IDENTIFIER_TAKEN);
            case "E0053" -> new OpsException(OpsError.CORE_WRITE_UNCERTAIN,
                    "参数已保存，刷新通知发送失败。可核对当前值后重试同一参数。");
            default -> upstreamFailure(write);
        };
    }

    private static OpsException upstreamFailure(boolean write) {
        return new OpsException(write ? OpsError.CORE_WRITE_UNCERTAIN : OpsError.CORE_UNAVAILABLE);
    }
}
