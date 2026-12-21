package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.shopsso.ShopAuthorization;
import groupbuy.ops.domain.shopsso.ShopAuthorizationPort;
import groupbuy.ops.domain.shopsso.ShopSsoException;
import groupbuy.ops.infrastructure.adapter.repository.ShopAuthorizationConfigurationStore;
import org.springframework.stereotype.Component;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.net.Proxy;
import java.util.Map;

/** 实时向商城核验当前登录、人员授权及单店资格。 */
@Component
public class MallShopAuthorizationGateway implements ShopAuthorizationPort {
    private final ShopAuthorizationConfigurationStore configs;
    private final ObjectMapper mapper;

    public MallShopAuthorizationGateway(ShopAuthorizationConfigurationStore configs, ObjectMapper mapper) {
        this.configs = configs;
        this.mapper = mapper;
    }

    @Override
    public ShopAuthorization verify(String mallId, String operatorId, String mallSessionId, String externalShopId) {
        HttpsURLConnection connection = null;
        try {
            var target = configs.destination(mallId);
            var body = mapper.writeValueAsBytes(Map.of("mallId", mallId, "operatorId", operatorId,
                    "mallSessionId", mallSessionId, "externalShopId", externalShopId));
            connection = (HttpsURLConnection) target.uri().toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(2000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Authorization", "Bearer " + target.credential());
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Cache-Control", "no-store");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (var output = connection.getOutputStream()) {
                output.write(body);
            }
            if (connection.getResponseCode() != 200) {
                throw ShopSsoException.unavailable();
            }
            try (var response = connection.getInputStream()) {
                int maxBytes = 16 * 1024;
                byte[] data = response.readNBytes(maxBytes + 1);
                return readAuthorization(data, maxBytes);
            }
        } catch (IOException failure) {
            throw ShopSsoException.unavailable();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private ShopAuthorization readAuthorization(byte[] data, int maxBytes) throws IOException {
        if (data.length > maxBytes) {
            throw ShopSsoException.unavailable();
        }
        JsonNode envelope = mapper.readTree(data);
        if (envelope == null || !"0000".equals(envelope.path("code").textValue())) {
            throw ShopSsoException.unavailable();
        }
        JsonNode decision = envelope.path("data");
        String result = field(decision, "decision", 32);
        return switch (result) {
            case "LOGIN_INVALID", "SHOP_ACCESS_DENIED" -> new ShopAuthorization(result, null, null, null, null, null);
            case "ALLOWED" -> new ShopAuthorization(result, field(decision, "permission", 16),
                    field(decision, "permissionVersion", 128), field(decision, "shopEligibility", 16),
                    field(decision, "shopEligibilityVersion", 128), field(decision, "shopName", 128));
            default -> throw ShopSsoException.unavailable();
        };
    }

    private static String field(JsonNode node, String key, int max) {
        String value = node.path(key).textValue();
        if (value == null || value.isBlank() || value.codePointCount(0, value.length()) > max) {
            throw ShopSsoException.unavailable();
        }
        return value;
    }
}
