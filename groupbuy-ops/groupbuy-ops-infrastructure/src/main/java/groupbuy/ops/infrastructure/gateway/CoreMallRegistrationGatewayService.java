package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallRegistrationRequestDTO;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallProfileResponseDTO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.util.Optional;
import java.util.regex.Pattern;

/** 调用拼团核心的幂等商城登记接口并校验确认结果。 */
@Component("coreMallRegistrationGateway")
public class CoreMallRegistrationGatewayService {
    private static final Pattern REGISTRATION_ID = Pattern.compile("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;
    private static final int CONNECT_TIMEOUT_MILLIS = 2_000;
    private static final int IO_TIMEOUT_MILLIS = 4_000;

    @Resource private ObjectMapper mapper;

    private final URI baseUrl;
    private final String token;

    /** 使用部署侧配置的核心管理地址和独立服务凭证。 */
    public CoreMallRegistrationGatewayService(@Value("${groupbuy.ops.core.base-url:}") String baseUrl,
                                       @Value("${groupbuy.ops.core.admin-token:}") String token) {
        this.baseUrl = configuredUrl(baseUrl);
        this.token = token;
    }

    /** 发送登记请求。传输失败或响应不完整时保留待确认语义。 */
    public String register(String registrationId, CoreMallRegistrationRequestDTO payload) {
        if (baseUrl == null || token.length() < 32 || token.chars().anyMatch(ch -> ch < 33 || ch > 126)) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        if (!REGISTRATION_ID.matcher(registrationId).matches()) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        URI endpoint = baseUrl.resolve("admin/group-buy/malls/onboarding/" + registrationId);
        HttpURLConnection connection = null;
        try {
            byte[] bytes = mapper.writeValueAsBytes(payload);
            connection = (HttpURLConnection) endpoint.toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            connection.setReadTimeout(IO_TIMEOUT_MILLIS);
            connection.setRequestMethod("PUT");
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(bytes.length);
            try (var output = connection.getOutputStream()) {
                output.write(bytes);
            }
            int status = connection.getResponseCode();
            if (status == 401 || status == 403) {
                throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
            }
            if (status < 200 || status >= 300) {
                throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
            }
            try (var input = connection.getInputStream()) {
                byte[] response = input.readNBytes(MAX_RESPONSE_BYTES + 1);
                if (response.length > MAX_RESPONSE_BYTES) {
                    throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
                }
                return credential(mapper.readTree(response), payload.mallId());
            }
        } catch (IOException failure) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** 按商城编号读取当前启用状态及已登记的回调地址。 */
    public Optional<CoreMallProfileResponseDTO> findProfile(String mallId) {
        if (baseUrl == null || token.length() < 32 || !token.chars().allMatch(ch -> ch >= 33 && ch <= 126)
                || mallId == null || !mallId.matches("[a-z0-9][a-z0-9_-]{0,31}")) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) baseUrl.resolve("admin/group-buy/malls/" + mallId).toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            connection.setReadTimeout(IO_TIMEOUT_MILLIS);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            int status = connection.getResponseCode();
            if (status == 404) {
                return Optional.empty();
            }
            if (status != 200) {
                throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
            }
            try (var input = connection.getInputStream()) {
                byte[] body = input.readNBytes(MAX_RESPONSE_BYTES + 1);
                if (body.length > MAX_RESPONSE_BYTES) {
                    throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
                }
                JsonNode response = mapper.readTree(body);
                if (response == null || !"0000".equals(response.path("code").asText())) {
                    throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
                }
                JsonNode data = response.path("data");
                if (!mallId.equals(data.path("mallId").asText()) || !data.path("enabled").isBoolean()
                        || !data.path("callbackUrl").isTextual()) {
                    throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
                }
                return Optional.of(new CoreMallProfileResponseDTO(mallId, data.path("enabled").asBoolean(),
                        data.path("callbackUrl").asText()));
            }
        } catch (IOException failure) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String credential(JsonNode result, String expectedMallId) {
        if (result == null) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        String code = result.path("code").asText();
        if ("E0054".equals(code)) {
            throw new OpsException(OpsErrorCodeEnum.MALL_IDENTIFIER_TAKEN);
        }
        JsonNode data = result.path("data");
        JsonNode issued = data.path("token");
        if (!"0000".equals(code) || !expectedMallId.equals(data.path("mallId").asText())
                || (!issued.isNull() && (!issued.isTextual() || issued.asText().isBlank()))) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        return issued.isNull() ? null : issued.asText();
    }

    private URI configuredUrl(String value) {
        try {
            URI url = URI.create(value);
            if (("http".equalsIgnoreCase(url.getScheme()) || "https".equalsIgnoreCase(url.getScheme()))
                    && url.getHost() != null && url.getRawUserInfo() == null && url.getRawQuery() == null
                    && url.getRawFragment() == null) {
                return value.endsWith("/") ? url : URI.create(value + "/");
            }
        } catch (IllegalArgumentException failure) {
            return null;
        }
        return null;
    }
}
