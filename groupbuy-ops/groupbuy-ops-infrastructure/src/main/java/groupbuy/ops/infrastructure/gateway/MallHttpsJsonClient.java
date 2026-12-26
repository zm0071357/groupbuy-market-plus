package groupbuy.ops.infrastructure.gateway;

import groupbuy.ops.domain.mall.integration.model.valobj.CallObservation;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.net.Proxy;
import java.net.URI;

/** 使用已核验的商城配置发起 HTTPS 请求，限制响应大小并拒绝重定向。 */
final class MallHttpsJsonClient {
    private MallHttpsJsonClient() {}

    static JsonNode post(ObjectMapper mapper, URI uri, String credential, Object request, int maxBytes) throws IOException {
        byte[] body = mapper.writeValueAsBytes(request);
        var connection = (HttpsURLConnection) uri.toURL().openConnection(Proxy.NO_PROXY);
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(2000);
            connection.setRequestMethod("POST");
            if (credential != null) {
                connection.setRequestProperty("Authorization", "Bearer " + credential);
            }
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Cache-Control", "no-store");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (var output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            CallObservation.http(status);
            if (status != 200) {
                throw new IOException("商城服务返回非成功状态");
            }
            try (var response = connection.getInputStream()) {
                byte[] data = response.readNBytes(maxBytes + 1);
                if (data.length > maxBytes) {
                    throw new IOException("商城服务响应超出长度上限");
                }
                JsonNode envelope = mapper.readTree(data);
                if (envelope == null || !"0000".equals(envelope.path("code").textValue())) {
                    throw new IOException("商城服务响应缺少成功标识");
                }
                return envelope.path("data");
            }
        } catch (IOException failure) {
            CallObservation.networkError(failure instanceof java.io.InterruptedIOException);
            throw failure;
        } finally {
            connection.disconnect();
        }
    }
}
