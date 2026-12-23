package groupbuy.market.plus.infrastructure.gateway;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.trade.adapter.port.MallMqRoutePort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** 在服务启动时读取和校验商城的 MQ 通知路由。 */
@Component
public class ConfiguredMallMqRoutes implements MallMqRoutePort {

    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final Pattern AMQP_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,254}");

    private final Map<String, Route> routes;

    /** 读取按商城编号配置的 JSON 路由表，未配置时所有商城均使用 HTTP。 */
    public ConfiguredMallMqRoutes(ObjectMapper mapper,
                                  @Value("${GROUPBUY_MALL_MQ_ROUTES:}") String configuredRoutes,
                                  @Value("${spring.rabbitmq.config.producer.exchange:}") String legacyExchange) {
        if (configuredRoutes.isBlank()) {
            routes = Map.of();
            return;
        }
        JsonNode root;
        try {
            root = mapper.reader()
                    .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(configuredRoutes);
        } catch (IOException e) {
            throw invalidRoutes();
        }
        if (!root.isObject()) {
            throw invalidRoutes();
        }
        Map<String, Route> configured = new HashMap<>();
        Set<Route> usedDestinations = new HashSet<>();
        root.fields().forEachRemaining(entry -> {
            String mallId = entry.getKey();
            JsonNode value = entry.getValue();
            String exchange = value.path("exchange").textValue();
            String routingKey = value.path("routingKey").textValue();
            if (!MALL_ID.matcher(mallId).matches() || !value.isObject() || value.size() != 2
                    || !validName(exchange) || !validName(routingKey)
                    || exchange.startsWith("amq.") || exchange.equals(legacyExchange)) {
                throw invalidRoutes();
            }
            Route destination = new Route(exchange, routingKey);
            if (!usedDestinations.add(destination)) {
                throw invalidRoutes();
            }
            configured.put(mallId, destination);
        });
        routes = Map.copyOf(configured);
    }

    @Override
    public Route findMallRoute(String mallId) {
        return routes.get(mallId);
    }

    private static boolean validName(String value) {
        return value != null && AMQP_NAME.matcher(value).matches();
    }

    private static IllegalArgumentException invalidRoutes() {
        return new IllegalArgumentException("GROUPBUY_MALL_MQ_ROUTES 商城 MQ 通知路由配置无效");
    }
}
