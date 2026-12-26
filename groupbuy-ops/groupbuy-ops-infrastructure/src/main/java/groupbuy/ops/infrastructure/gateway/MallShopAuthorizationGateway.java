package groupbuy.ops.infrastructure.gateway;

import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsAuthorizationPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.domain.shop.access.adapter.port.ShopAuthorizationPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.infrastructure.adapter.repository.ShopAuthorizationConfigurationStore;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

/** 通过商城既有核验地址验证商城运营或单店权限。 */
@Component
public class MallShopAuthorizationGateway implements ShopAuthorizationPort, MallOperationsAuthorizationPort {
    @jakarta.annotation.Resource
    private DeveloperLogRepository calls;

    private static final int MAX_RESPONSE_BYTES = 16 * 1024;
    private final ShopAuthorizationConfigurationStore configs;
    private final ObjectMapper mapper;

    public MallShopAuthorizationGateway(ShopAuthorizationConfigurationStore configs, ObjectMapper mapper) {
        this.configs = configs;
        this.mapper = mapper;
    }

    @Override
    public ShopAuthorization verify(String mallId, String operatorId, String mallSessionId, String externalShopId) {
        return MallServiceCalls.measure(calls, mallId, "SHOP_AUTH", () -> verifyFromMall(mallId, operatorId, mallSessionId, externalShopId));
    }

    private ShopAuthorization verifyFromMall(String mallId, String operatorId, String mallSessionId, String externalShopId) {
        JsonNode decision = verify(mallId, Map.of("mallId", mallId, "operatorId", operatorId,
                "mallSessionId", mallSessionId, "externalShopId", externalShopId));
        String result = field(decision, "decision", 32);
        return switch (result) {
            case "LOGIN_INVALID", "SHOP_ACCESS_DENIED" -> new ShopAuthorization(result, null, null, null, null, null);
            case "ALLOWED" -> new ShopAuthorization(result, field(decision, "permission", 16),
                    field(decision, "permissionVersion", 128), field(decision, "shopEligibility", 16),
                    field(decision, "shopEligibilityVersion", 128), field(decision, "shopName", 128));
            default -> throw ShopSsoException.unavailable();
        };
    }

    @Override
    public Decision verifyOperations(String mallId, String operatorId, String mallSessionId) {
        return MallServiceCalls.measure(calls, mallId, "SHOP_AUTH", () -> verifyOperationsFromMall(mallId, operatorId, mallSessionId));
    }

    private Decision verifyOperationsFromMall(String mallId, String operatorId, String mallSessionId) {
        return operationsDecision(verify(mallId, Map.of("mallId", mallId, "operatorId", operatorId,
                "mallSessionId", mallSessionId, "scope", SCOPE)));
    }

    static Decision operationsDecision(JsonNode decision) {
        String result = field(decision, "decision", 32);
        return switch (result) {
            case "LOGIN_INVALID", "SHOP_ACCESS_DENIED" -> new Decision(result, null);
            case "ALLOWED" -> {
                // 未升级的商城可能误返回单店授权，不能将其提升为商城级授权。
                if (decision.hasNonNull("permission") || decision.hasNonNull("shopEligibility")
                        || decision.hasNonNull("shopEligibilityVersion") || decision.hasNonNull("shopName")
                        || decision.hasNonNull("externalShopId")
                        || (decision.hasNonNull("scope") && !SCOPE.equals(decision.path("scope").textValue()))) {
                    throw ShopSsoException.unavailable();
                }
                yield new Decision(result, field(decision, "permissionVersion", 128));
            }
            default -> throw ShopSsoException.unavailable();
        };
    }

    private JsonNode verify(String mallId, Map<String, String> request) {
        try {
            var target = configs.destination(mallId);
            return MallHttpsJsonClient.post(mapper, target.uri(), target.credential(), request, MAX_RESPONSE_BYTES);
        } catch (IOException failure) {
            throw ShopSsoException.unavailable();
        }
    }

    private static String field(JsonNode node, String key, int max) {
        String value = node.path(key).textValue();
        if (value == null || value.isBlank() || value.codePointCount(0, value.length()) > max) {
            throw ShopSsoException.unavailable();
        }
        return value;
    }
}
