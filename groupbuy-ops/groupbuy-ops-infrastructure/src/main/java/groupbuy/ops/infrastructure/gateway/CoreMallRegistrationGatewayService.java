package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.mall.adapter.port.ICoreMallManagementPort;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** 调用拼团核心的商城入驻与正式商城管理接口。 */
@Component("coreMallRegistrationGateway")
public class CoreMallRegistrationGatewayService implements ICoreMallManagementPort {
    private static final String MALLS_PATH = "admin/group-buy/malls";
    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final int LIST_MAX_RESPONSE_BYTES = 256 * 1024;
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
                JsonNode callback = data.path("callbackUrl");
                if (!mallId.equals(data.path("mallId").asText()) || !data.path("enabled").isBoolean()
                        || (!callback.isTextual() && !callback.isNull() && !callback.isMissingNode())) {
                    throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
                }
                return Optional.of(new CoreMallProfileResponseDTO(mallId, data.path("enabled").asBoolean(),
                        callback.textValue(), data.path("name").textValue()));
            }
        } catch (IOException failure) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    @Override
    public List<MallVO> listMalls(String afterMallId, int limit) {
        if (afterMallId == null || (!afterMallId.isEmpty() && !MALL_ID.matcher(afterMallId).matches())
                || limit < 1 || limit > 100) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        JsonNode data = manage("GET", MALLS_PATH + "?afterMallId=" + afterMallId + "&limit=" + limit, null);
        if (!data.isArray() || data.size() > limit) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        List<MallVO> rows = new ArrayList<>(data.size());
        for (JsonNode row : data) {
            String mallId = row.path("mallId").asText();
            if (!MALL_ID.matcher(mallId).matches()
                    || !row.path("enabled").isBoolean() || !row.path("name").isTextual()) {
                throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
            }
            rows.add(new MallVO(mallId, row.path("name").textValue(), row.path("enabled").booleanValue()));
        }
        return List.copyOf(rows);
    }

    @Override
    public CredentialVO registerMall(String mallId, String name) {
        JsonNode payload = mapper.createObjectNode().put("mallId", mallId).put("name", name);
        return issuedCredential(manage("POST", MALLS_PATH, payload), mallId);
    }

    @Override
    public void renameMall(String mallId, String name) {
        manage("PUT", mallOperation(mallId, "profile"), Map.of("name", name));
    }

    @Override
    public void setMallEnabled(String mallId, boolean enabled) {
        manage("PUT", mallOperation(mallId, "enabled"), Map.of("enabled", enabled));
    }

    @Override
    public CredentialVO rotateMallCredential(String mallId) {
        return issuedCredential(manage("POST", mallOperation(mallId, "rotate-credential"), null), mallId);
    }

    private String mallOperation(String mallId, String operation) {
        if (mallId == null || !MALL_ID.matcher(mallId).matches()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        return MALLS_PATH + "/" + mallId + "/" + operation;
    }

    private CredentialVO issuedCredential(JsonNode data, String expectedMallId) {
        JsonNode issued = data.path("token");
        if (!expectedMallId.equals(data.path("mallId").asText()) || !issued.isTextual() || issued.textValue().isBlank()) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        return new CredentialVO(expectedMallId, issued.textValue());
    }

    private JsonNode manage(String method, String path, Object payload) {
        if (baseUrl == null || token.length() < 32 || token.chars().anyMatch(ch -> ch < 33 || ch > 126)) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        boolean write = !"GET".equals(method);
        OpsErrorCodeEnum incomplete = write ? OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN : OpsErrorCodeEnum.CORE_UNAVAILABLE;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) baseUrl.resolve(path).toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            connection.setReadTimeout(IO_TIMEOUT_MILLIS);
            connection.setRequestMethod(method);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            if (write) {
                byte[] bytes = payload == null ? new byte[0] : mapper.writeValueAsBytes(payload);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setDoOutput(true);
                // 固定长度流式写入，响应不明时由操作者核对，避免自动重发轮换。
                connection.setFixedLengthStreamingMode(bytes.length);
                try (var output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }
            int status = connection.getResponseCode();
            int maxBytes = write ? MAX_RESPONSE_BYTES : LIST_MAX_RESPONSE_BYTES;
            if (status < 200 || status >= 300) {
                throw new OpsException(switch (status) {
                    case 400 -> OpsErrorCodeEnum.INVALID_PARAMETER;
                    case 401, 403 -> OpsErrorCodeEnum.CORE_UNAVAILABLE;
                    case 404 -> OpsErrorCodeEnum.NOT_FOUND;
                    case 409 -> OpsErrorCodeEnum.CONFLICT;
                    default -> incomplete;
                });
            }
            try (var input = connection.getInputStream()) {
                byte[] bytes = input.readNBytes(maxBytes + 1);
                if (bytes.length > maxBytes) {
                    throw new OpsException(incomplete);
                }
                JsonNode envelope = mapper.readTree(bytes);
                if (envelope == null || !envelope.path("code").isTextual()) {
                    throw new OpsException(incomplete);
                }
                String code = envelope.path("code").textValue();
                if (!"0000".equals(code)) {
                    throw new OpsException(switch (code) {
                        case "0002" -> OpsErrorCodeEnum.INVALID_PARAMETER;
                        case "0003", "E0054" -> OpsErrorCodeEnum.MALL_IDENTIFIER_TAKEN;
                        case "0004" -> OpsErrorCodeEnum.NOT_FOUND;
                        case "E0043" -> OpsErrorCodeEnum.CORE_UNAVAILABLE;
                        default -> incomplete;
                    });
                }
                return envelope.path("data");
            }
        } catch (IOException failure) {
            throw new OpsException(incomplete);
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
