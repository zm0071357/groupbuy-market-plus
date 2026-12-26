package groupbuy.ops.infrastructure.gateway;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.domain.mall.management.model.valobj.MallNotificationConfigVO;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.onboarding.adapter.port.ICoreMallRegistrationPort.MallRegistrationCredentialVO;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallRegistrationRequestDTO;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallProfileResponseDTO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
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
    private static final Pattern ALLOCATED_MALL_ID = Pattern.compile("[1-9][0-9]{9}");
    private static final Pattern REGISTRATION_ID = Pattern.compile("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;
    private static final int CONNECT_TIMEOUT_MILLIS = 2_000;
    private static final int IO_TIMEOUT_MILLIS = 4_000;

    @Resource private ObjectMapper mapper;

    private final URI baseUrl;
    private final String token;
    private final CoreManagementHttpClient management;

    /** 使用部署侧配置的核心管理地址和独立服务凭证。 */
    public CoreMallRegistrationGatewayService(@Value("${groupbuy.ops.core.base-url:}") String baseUrl,
                                       @Value("${groupbuy.ops.core.admin-token:}") String token) {
        this.baseUrl = CoreManagementHttpClient.configuredUrl(baseUrl);
        this.token = token;
        this.management = new CoreManagementHttpClient(this.baseUrl, token);
    }

    /** 发送登记请求。传输失败或响应不完整时保留待确认语义。 */
    public MallRegistrationCredentialVO register(String registrationId, CoreMallRegistrationRequestDTO payload) {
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
                return onboardingCredential(mapper.readTree(response), payload.mallId());
            }
        } catch (IOException failure) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** 供已有商城授权与商铺回调流程查询服务端持有的商城编号。 */
    public Optional<CoreMallProfileResponseDTO> findProfile(String mallId) {
        return findProfile(mallId, OpsPlatformEnum.EXTERNAL).or(() -> findProfile(mallId, OpsPlatformEnum.INTERNAL));
    }

    private Optional<CoreMallProfileResponseDTO> findProfile(String mallId, OpsPlatformEnum scope) {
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
            connection.setRequestProperty("X-Ops-Mall-Scope", scope.name());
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
    public List<MallVO> listMalls(OpsPlatformEnum scope, Long ownerAccountId, String afterMallId, int limit) {
        if (afterMallId == null || (!afterMallId.isEmpty() && !MALL_ID.matcher(afterMallId).matches())
                || limit < 1 || limit > 100) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        String path = MALLS_PATH + "?afterMallId=" + afterMallId + "&limit=" + limit;
        if (ownerAccountId != null) {
            path += "&ownerAccountId=" + ownerAccountId;
        }
        JsonNode data = manage("GET", path, null, scope);
        if (!data.isArray() || data.size() > limit) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        List<MallVO> rows = new ArrayList<>(data.size());
        for (JsonNode row : data) {
            rows.add(toMall(row, scope, ownerAccountId, "callbackUrl"));
        }
        return List.copyOf(rows);
    }

    @Override
    public MallVO findMall(OpsPlatformEnum scope, Long ownerAccountId, String mallId) {
        String path = withOwner(mallPath(mallId), ownerAccountId);
        MallVO mall = toMall(manage("GET", path, null, scope), scope, ownerAccountId, "tradeCallbackUrl");
        if (!mallId.equals(mall.mallId())) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        return mall;
    }

    private MallVO toMall(JsonNode row, OpsPlatformEnum scope, Long ownerAccountId, String callbackField) {
        String mallId = row.path("mallId").asText();
        if (!MALL_ID.matcher(mallId).matches() || !row.path("enabled").isBoolean() || !row.path("name").isTextual()) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        String returnedScope = row.path("scope").asText(OpsPlatformEnum.EXTERNAL.name());
        String notifyType = row.path("notifyType").asText(MallNotificationConfigVO.HTTP);
        if (!scope.name().equals(returnedScope) || (!MallNotificationConfigVO.HTTP.equals(notifyType)
                && (scope != OpsPlatformEnum.INTERNAL || !MallNotificationConfigVO.MQ.equals(notifyType)))) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        boolean internal = scope == OpsPlatformEnum.INTERNAL;
        Long returnedOwner = row.path("ownerAccountId").isIntegralNumber() && row.path("ownerAccountId").canConvertToLong()
                ? row.path("ownerAccountId").longValue() : null;
        if (ownerAccountId != null && !ownerAccountId.equals(returnedOwner)) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        return new MallVO(mallId, row.path("name").textValue(), row.path("enabled").booleanValue(),
                scope, notifyType, internal ? row.path(callbackField).textValue() : null,
                internal ? row.path("mqExchange").textValue() : null,
                internal ? row.path("mqRoutingKey").textValue() : null, internal ? returnedOwner : null);
    }

    @Override
    public CredentialVO registerMall(OpsPlatformEnum scope, String mallId, String name, Long ownerAccountId, MallNotificationConfigVO notify) {
        ObjectNode payload = mapper.createObjectNode().put("mallId", mallId).put("name", name);
        if (ownerAccountId != null) {
            payload.put("ownerAccountId", ownerAccountId);
        }
        writeNotification(payload, notify);
        return issuedCredential(manage("POST", MALLS_PATH, payload, scope), mallId);
    }

    @Override
    public void updateMall(OpsPlatformEnum scope, Long ownerAccountId, String mallId, String name, MallNotificationConfigVO notify) {
        ObjectNode payload = mapper.createObjectNode().put("name", name);
        writeNotification(payload, notify);
        manage("PUT", withOwner(mallOperation(mallId, "profile"), ownerAccountId), payload, scope);
    }

    @Override
    public void updateMallNotification(OpsPlatformEnum scope, Long ownerAccountId, String mallId, MallNotificationConfigVO notify) {
        ObjectNode payload = mapper.createObjectNode();
        writeNotification(payload, notify);
        manage("PUT", withOwner(mallOperation(mallId, "notification"), ownerAccountId), payload, scope);
    }

    private static void writeNotification(ObjectNode payload, MallNotificationConfigVO notify) {
        if (notify == null) {
            return;
        }
        payload.put("notifyType", notify.notifyType());
        if (MallNotificationConfigVO.HTTP.equals(notify.notifyType())) {
            payload.put("callbackUrl", notify.callbackUrl());
        }
    }

    @Override
    public void setMallEnabled(OpsPlatformEnum scope, String mallId, boolean enabled) {
        manage("PUT", mallOperation(mallId, "enabled"), Map.of("enabled", enabled), scope);
    }

    @Override
    public CredentialVO rotateMallCredential(OpsPlatformEnum scope, String mallId) {
        return issuedCredential(manage("POST", mallOperation(mallId, "rotate-credential"), null, scope), mallId);
    }

    private String mallOperation(String mallId, String operation) {
        return mallPath(mallId) + "/" + operation;
    }

    private String mallPath(String mallId) {
        if (mallId == null || !MALL_ID.matcher(mallId).matches()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        return MALLS_PATH + "/" + mallId;
    }

    private String withOwner(String path, Long ownerAccountId) {
        return ownerAccountId == null ? path : path + "?ownerAccountId=" + ownerAccountId;
    }

    private CredentialVO issuedCredential(JsonNode data, String expectedMallId) {
        JsonNode issued = data.path("token");
        if (!expectedMallId.equals(data.path("mallId").asText()) || !issued.isTextual() || issued.textValue().isBlank()) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        return new CredentialVO(expectedMallId, issued.textValue());
    }

    private JsonNode manage(String method, String path, Object payload, OpsPlatformEnum scope) {
        JsonNode envelope = management.exchange(mapper, method, path, payload, scope.name());
        String code = envelope.path("code").textValue();
        if (!"0000".equals(code)) {
            throw new OpsException(switch (code) {
                case "E0061" -> OpsErrorCodeEnum.CONFLICT;
                case "E0062" -> OpsErrorCodeEnum.CORE_UNAVAILABLE;
                case "0002" -> OpsErrorCodeEnum.INVALID_PARAMETER;
                case "0003", "E0054" -> OpsErrorCodeEnum.MALL_IDENTIFIER_TAKEN;
                case "0004" -> OpsErrorCodeEnum.NOT_FOUND;
                case "E0043" -> OpsErrorCodeEnum.CORE_UNAVAILABLE;
                default -> "GET".equals(method) ? OpsErrorCodeEnum.CORE_UNAVAILABLE : OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN;
            });
        }
        return envelope.path("data");
    }

    private MallRegistrationCredentialVO onboardingCredential(JsonNode result, String expectedMallId) {
        if (result == null) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        String code = result.path("code").asText();
        if ("E0054".equals(code)) {
            throw new OpsException(OpsErrorCodeEnum.MALL_IDENTIFIER_TAKEN);
        }
        JsonNode data = result.path("data");
        JsonNode issued = data.path("token");
        String mallId = data.path("mallId").textValue();
        boolean validMallId = expectedMallId == null
                ? mallId != null && ALLOCATED_MALL_ID.matcher(mallId).matches()
                : expectedMallId.equals(mallId);
        if (!"0000".equals(code) || !validMallId
                || (!issued.isNull() && (!issued.isTextual() || issued.asText().isBlank()))) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        return new MallRegistrationCredentialVO(mallId, issued.textValue());
    }

    @Override
    public WebhookStatusVO webhookStatus(String mallId) {
        JsonNode data = manage("GET", mallOperation(mallId, "webhook-key"), null, OpsPlatformEnum.EXTERNAL);
        JsonNode active = data.path("activeVersion");
        if (!mallId.equals(data.path("mallId").textValue()) || !data.path("revision").isInt()
                || (!active.isNull() && !active.isMissingNode() && !active.isInt())
                || !data.path("pending").isBoolean() || !data.path("legacy").isBoolean() || !data.path("ready").isBoolean()) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        return new WebhookStatusVO(data.get("revision").intValue(), active.isInt() ? active.intValue() : null,
                data.get("pending").booleanValue(), data.get("legacy").booleanValue(), data.get("ready").booleanValue(),
                data.path("changedAt").textValue());
    }

    @Override
    public WebhookSecretVO generateWebhook(String mallId, long accountId, int revision) {
        JsonNode data = manage("POST", mallOperation(mallId, "webhook-key/generate"),
                Map.of("accountId", accountId, "revision", revision), OpsPlatformEnum.EXTERNAL);
        String secret = data.path("secret").textValue();
        if (!mallId.equals(data.path("mallId").textValue()) || !data.path("version").isInt()
                || data.get("version").intValue() != revision + 1 || secret == null || !secret.matches("[A-Za-z0-9+/]{43}=")) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        return new WebhookSecretVO(revision + 1, secret);
    }

    @Override
    public void activateWebhook(String mallId, long accountId, int revision) {
        manage("POST", mallOperation(mallId, "webhook-key/activate"),
                Map.of("accountId", accountId, "revision", revision), OpsPlatformEnum.EXTERNAL);
    }
}
