package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;

/** 复用核心管理接口的服务凭证、超时和响应读取规则。 */
final class CoreManagementHttpClient {
    private static final int CONNECT_TIMEOUT_MILLIS = 2_000;
    private static final int IO_TIMEOUT_MILLIS = 4_000;
    private static final int MAX_WRITE_RESPONSE_BYTES = 16 * 1024;
    private static final int MAX_READ_RESPONSE_BYTES = 256 * 1024;

    private final URI baseUrl;
    private final String token;

    CoreManagementHttpClient(URI baseUrl, String token) {
        this.baseUrl = baseUrl;
        this.token = token;
    }

    /** 请求核心并读取业务响应。连接中断或响应异常时，写入结果需要由调用方确认。 */
    JsonNode exchange(ObjectMapper mapper, String method, String path, Object payload) {
        return exchange(mapper, method, path, payload, null);
    }

    /** 商城管理由运营会话许可发送归属，通用管理接口无需该头。 */
    JsonNode exchange(ObjectMapper mapper, String method, String path, Object payload, String scope) {
        if (baseUrl == null || token == null || token.length() < 32 || token.chars().anyMatch(ch -> ch < 33 || ch > 126)) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        boolean write = !"GET".equals(method);
        OpsErrorCodeEnum incomplete = write ? OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN : OpsErrorCodeEnum.CORE_UNAVAILABLE;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) baseUrl.resolve(path).toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            // 双步骤模拟通知单步上限 3 秒，管理请求为两次发送保留时间。
            connection.setReadTimeout(path.endsWith("/diagnostics/simulate") ? 9000 : IO_TIMEOUT_MILLIS);
            connection.setRequestMethod(method);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            if (scope != null) {
                connection.setRequestProperty("X-Ops-Mall-Scope", scope);
            }
            if (write) {
                byte[] bytes = payload == null ? new byte[0] : mapper.writeValueAsBytes(payload);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setDoOutput(true);
                // 固定长度流式写入，连接异常时由操作者核对结果，避免自动重发。
                connection.setFixedLengthStreamingMode(bytes.length);
                try (var output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new OpsException(switch (status) {
                    case 400 -> OpsErrorCodeEnum.INVALID_PARAMETER;
                    case 401, 403 -> OpsErrorCodeEnum.CORE_UNAVAILABLE;
                    case 404 -> OpsErrorCodeEnum.NOT_FOUND;
                    case 409 -> OpsErrorCodeEnum.CONFLICT;
                    default -> incomplete;
                });
            }
            int maxBytes = write ? MAX_WRITE_RESPONSE_BYTES : MAX_READ_RESPONSE_BYTES;
            try (var input = connection.getInputStream()) {
                byte[] body = input.readNBytes(maxBytes + 1);
                if (body.length > maxBytes) {
                    throw new OpsException(incomplete);
                }
                JsonNode envelope = mapper.readTree(body);
                if (envelope == null || !envelope.path("code").isTextual()) {
                    throw new OpsException(incomplete);
                }
                return envelope;
            }
        } catch (IOException failure) {
            throw new OpsException(incomplete);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** 解析部署配置的核心管理地址，保留基础路径。 */
    static URI configuredUrl(String value) {
        if (value == null) {
            return null;
        }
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
