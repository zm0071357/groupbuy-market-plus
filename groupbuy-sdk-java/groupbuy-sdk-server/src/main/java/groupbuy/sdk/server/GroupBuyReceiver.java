package groupbuy.sdk.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import groupbuy.sdk.model.*;
import groupbuy.sdk.protocol.JsonCodec;
import groupbuy.sdk.server.protocol.*;
import groupbuy.sdk.server.provider.*;
import groupbuy.sdk.server.notify.*;
import groupbuy.sdk.server.security.WebhookVerifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Supplier;
import static groupbuy.sdk.protocol.Checks.*;
import static groupbuy.sdk.server.protocol.OutboundResponse.*;

/** 单商城接收器，按明确注册的本地路径路由，业务查询均在调用线程实时执行。 */
public final class GroupBuyReceiver {
    private final NotificationDispatcher notifications;
    private final SimulationDispatcher simulations;
    private final String mallId;
    private final Map<String,Endpoint> routes;
    private final Map<Endpoint,String> credentials;
    private final AuthorizationProvider authorization;
    private final ShopDirectoryProvider shops;
    private final SkuProvider sku;
    private final CustomerEligibilityProvider customer;

    private GroupBuyReceiver(Builder builder) {
        mallId = builder.mallId;
        notifications = builder.notifications;
        simulations = builder.simulations;
        authorization = builder.authorization;
        shops = builder.shops;
        sku = builder.sku;
        customer = builder.customer;
        credentials = new EnumMap<>(builder.credentials);
        Map<String,Endpoint> registered = new LinkedHashMap<>();
        for (Endpoint e : builder.enabled) {
            String path = builder.paths.getOrDefault(e, e.getPath());
            require(path.matches("(?:/[A-Za-z0-9_-]+)+") && registered.put(path,e) == null, "端点路径 " + e.getKey());
            require((e == Endpoint.SIMULATION) == Endpoint.SIMULATION.getPath().equals(path), "测试路由不可复用");
            require(available(e), "缺少业务实现 " + e.getKey());
        }
        routes = Collections.unmodifiableMap(registered);
    }

    private boolean available(Endpoint e) {
        switch (e) {
            case SIMULATION: return simulations != null;
            case NOTIFY: return notifications != null;
            case AUTH: return authorization != null;
            case PROFILE: return shops != null;
            case SEARCH: case VERIFY: return sku != null;
            case CUSTOMER: return customer != null;
            default: return false;
        }
    }

    public static Builder builder(String id) { return new Builder(id); }
    public Map<String,Endpoint> routes() { return routes; }

    /** 请求解析与商城业务执行分开处理，业务异常不得伪装成空结果。 */
    public OutboundResponse handle(InboundRequest request) {
        Endpoint endpoint = routes.get(request.getPath());
        if (endpoint == null) return text(404,"NOT_FOUND");
        if (!endpoint.method().equals(request.getMethod())) return text(405,"METHOD_NOT_ALLOWED");
        if (request.size() > endpoint.requestLimit()) return text(413,"BODY_TOO_LARGE");
        if (endpoint == Endpoint.SIMULATION) return simulations.dispatch(request);
        if (endpoint == Endpoint.NOTIFY) return notifications.dispatch(request);
        String token = credentials.get(endpoint);
        if (token != null && !matches(token, request.single("Authorization"))) return text(401,"UNAUTHORIZED");
        Supplier<Object> invoke;
        try {
            if (endpoint == Endpoint.CUSTOMER) {
                CustomerQuery query = new CustomerQuery(mallId,id(request.getUserId(),128,"userId"));
                invoke = () -> Responses.customer(customer.find(query));
            } else {
                ObjectNode data = JsonCodec.read(request.getBody());
                if (!mallId.equals(data.path("mallId").textValue())) return text(403,"WRONG_MALL");
                invoke = query(endpoint, data, request.getBody());
            }
        } catch (IOException | IllegalArgumentException ex) {
            return text(400,"INVALID_REQUEST");
        }
        try {
            Object result = invoke.get();
            if (endpoint == Endpoint.CUSTOMER) return json(result, endpoint.getResponseLimit());
            Map<String,Object> response = new LinkedHashMap<>();
            response.put("code","0000");
            response.put("info","成功");
            response.put("data",result);
            return json(response,endpoint.getResponseLimit());
        } catch (RuntimeException failure) {
            return text(503,"UNAVAILABLE");
        }
    }

    private boolean matches(String token, String header) {
        return header != null && header.regionMatches(true,0,"Bearer ",0,7)
                && MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), header.substring(7).getBytes(StandardCharsets.UTF_8));
    }

    private Supplier<Object> query(Endpoint endpoint, ObjectNode data, byte[] body) throws IOException {
        switch (endpoint) {
            case AUTH:
                id(data.path("operatorId").textValue(),128,"operatorId");
                id(data.path("mallSessionId").textValue(),128,"mallSessionId");
                if ("MALL_OPERATIONS".equals(data.path("scope").textValue())) {
                    require(!data.hasNonNull("externalShopId"),"scope");
                    OperationsGrantQuery ops = JsonCodec.decode(body, OperationsGrantQuery.class);
                    return () -> Responses.operations(authorization.verifyOperations(ops));
                }
                require(!data.hasNonNull("scope") || "SHOP".equals(data.path("scope").textValue()), "scope");
                id(data.path("externalShopId").textValue(),128,"externalShopId");
                ShopGrantQuery grant = JsonCodec.decode(body, ShopGrantQuery.class);
                return () -> Responses.shop(authorization.verifyShop(grant));
            case PROFILE:
                batch(data,"externalShopIds",128);
                ShopBatchQuery shopsQuery = JsonCodec.decode(body, ShopBatchQuery.class);
                return () -> Responses.directory(shops.findShops(shopsQuery), shopsQuery.getExternalShopIds());
            case SEARCH:
                id(data.path("externalShopId").textValue(),128,"externalShopId");
                SkuSearchQuery search = JsonCodec.decode(body, SkuSearchQuery.class);
                require(search.getLimit() != null && search.getLimit() > 0 && search.getLimit() <= 100, "limit");
                require(search.getKeyword() == null || search.getKeyword().length() <= 64, "keyword");
                require(search.getCursor() == null || search.getCursor().length() <= 256, "cursor");
                return () -> Responses.search(sku.search(search), search.getLimit());
            case VERIFY:
                id(data.path("externalShopId").textValue(),128,"externalShopId");
                batch(data,"skuIds",32);
                SkuVerifyQuery verify = JsonCodec.decode(body, SkuVerifyQuery.class);
                return () -> Responses.verify(sku.verify(verify), verify.getSkuIds());
            default: throw new IllegalArgumentException("未知路由");
        }
    }

    private void batch(ObjectNode data, String name, int max) {
        require(data.path(name).isArray() && data.get(name).size() > 0 && data.get(name).size() <= 100, name);
        Set<String> seen = new HashSet<>();
        data.get(name).forEach(node -> {
            String value = id(node.textValue(), max, name);
            require(seen.add(value) && (!"skuIds".equals(name) || value.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,31}")),name);
        });
    }

    /** 注册服务时开启对应能力，可用 only 限制该进程的公开范围。 */
    public static final class Builder {
        private final String mallId;
        private final Map<Endpoint,String> paths = new EnumMap<>(Endpoint.class);
        private final Map<Endpoint,String> credentials = new EnumMap<>(Endpoint.class);
        private final Set<Endpoint> enabled = EnumSet.noneOf(Endpoint.class);
        private SimulationDispatcher simulations;

        /** 仅显式启用的测试入口接收模拟事件。 */
        public Builder simulations(SimulationHandler handler, WebhookVerifier verifier) {
            simulations = new SimulationDispatcher(mallId,handler,verifier);
            enabled.add(Endpoint.SIMULATION);
            return this;
        }
        private NotificationDispatcher notifications;
        public Builder notifications(TradeNotificationHandler handler, WebhookVerifier verifier) {
            notifications = new NotificationDispatcher(mallId,handler,verifier);
            enabled.add(Endpoint.NOTIFY);
            return this;
        }
        private AuthorizationProvider authorization;
        private ShopDirectoryProvider shops;
        private SkuProvider sku;
        private CustomerEligibilityProvider customer;
        private Builder(String id) { mallId = mall(id); }
        public Builder authorization(AuthorizationProvider service) { authorization = service; enabled.add(Endpoint.AUTH); return this; }
        public Builder shops(ShopDirectoryProvider service) { shops = service; enabled.add(Endpoint.PROFILE); return this; }
        public Builder sku(SkuProvider service) { sku = service; enabled.add(Endpoint.SEARCH); enabled.add(Endpoint.VERIFY); return this; }
        public Builder customer(CustomerEligibilityProvider service) { customer = service; enabled.add(Endpoint.CUSTOMER); return this; }
        public Builder only(Set<Endpoint> chosen) { enabled.clear(); enabled.addAll(chosen); return this; }
        public Builder path(Endpoint e, String path) { paths.put(e, path); return this; }
        public Builder bearer(Endpoint e, String token) {
            require(e != Endpoint.NOTIFY && e != Endpoint.SIMULATION && token != null && token.length() >= 32 && token.length() <= 512
                    && token.matches("[A-Za-z0-9._~+/-]+=*"), "Bearer " + e.getKey());
            credentials.put(e,token);
            return this;
        }
        public GroupBuyReceiver build() {
            require(!enabled.isEmpty(),"至少启用一个接收路由");
            return new GroupBuyReceiver(this);
        }
    }
}
