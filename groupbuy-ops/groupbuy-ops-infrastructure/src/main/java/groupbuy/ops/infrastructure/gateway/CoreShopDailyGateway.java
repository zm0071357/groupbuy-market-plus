package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopDailyCorePort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** 调用受控核心接口发布、对账或结束日常拼团。 */
@Component
public class CoreShopDailyGateway implements ShopDailyCorePort {
    private final String base;
    private final String token;
    private final ObjectMapper mapper;

    public CoreShopDailyGateway(@Value("${groupbuy.ops.core.base-url:}") String base,
                                @Value("${groupbuy.ops.core.admin-token:}") String token, ObjectMapper mapper) {
        this.base = base.endsWith("/") ? base : base + "/";
        this.token = token;
        this.mapper = mapper;
    }

    @Override
    public boolean overlaps(String mallId, String merchantId, ShopDailyActivity.Spec spec) {
        String path = "internal/ops/v1/shop-daily/conflict?mallId=" + encode(mallId)
                + "&merchantId=" + encode(merchantId) + "&skuId=" + encode(spec.skuId())
                + "&startTime=" + encode(spec.startTime().toString()) + "&endTime=" + encode(spec.endTime().toString());
        JsonNode result = call(path, "GET", null, false);
        if (result == null || !result.path("conflict").isBoolean()) {
            throw unavailable();
        }
        return result.path("conflict").booleanValue();
    }

    @Override
    public Optional<String> find(ShopDailyActivity activity) {
        return find(activity, "shop-daily");
    }

    Optional<String> find(ShopDailyActivity activity, String route) {
        return Optional.ofNullable(call(activity, route, "GET", "", null)).map(CoreShopDailyGateway::activityId);
    }

    @Override
    public String open(ShopDailyActivity activity) {
        return open(activity, "shop-daily");
    }

    String open(ShopDailyActivity activity, String route) {
        var spec = activity.spec();
        var body = new LinkedHashMap<String, Object>(scope(activity));
        body.put("skuId", spec.skuId());
        body.put("goodsName", activity.goodsName());
        body.put("originalPrice", activity.originalPrice());
        body.put("name", spec.name());
        body.put("playType", spec.playType());
        body.put("startTime", spec.startTime().toString());
        body.put("endTime", spec.endTime().toString());
        body.put("validMinutes", spec.validMinutes());
        body.put("userLimit", spec.userLimit());
        body.put("tiers", spec.tiers());
        if ("OLD_BRINGS_NEW".equals(spec.playType())) {
            body.put("customerNewDays", spec.customerNewDays());
            body.put("customerMaxCompletedOrders", spec.customerMaxCompletedOrders());
        }
        if (spec.requiredAudienceTagId() != null) {
            body.put("requiredAudienceTagId", spec.requiredAudienceTagId());
        }
        body.put("requiredAudienceTagIds", spec.requiredAudienceTagIds());
        body.put("audienceTagMatchMode", spec.audienceTagMatchMode());
        if (spec.skipGroupPrice() != null) {
            body.put("skipGroupPrice", spec.skipGroupPrice());
        }
        return activityId(call(activity, route, "PUT", "", body));
    }

    @Override
    public void end(ShopDailyActivity activity) {
        end(activity, false);
    }

    @Override
    public void end(ShopDailyActivity activity, boolean platformTakedown) {
        end(activity, "shop-daily", platformTakedown);
    }

    @Override
    public void endDirect(String mallId, String merchantId, long activityId, boolean platformTakedown) {
        call("internal/ops/v1/direct-mall-activities/" + activityId + endSuffix(platformTakedown), "POST",
                Map.of("mallId", mallId, "merchantId", merchantId), false);
    }

    void end(ShopDailyActivity activity, String route, boolean platformTakedown) {
        call(activity, route, "POST", endSuffix(platformTakedown), scope(activity));
    }

    private String endSuffix(boolean platformTakedown) {
        return platformTakedown ? "/end?platformTakedown=true" : "/end";
    }

    private JsonNode call(ShopDailyActivity activity, String route, String method, String suffix, Map<String, ?> body) {
        String path = "internal/ops/v1/" + route + "/" + encode(activity.publicationId()) + suffix;
        if ("GET".equals(method)) {
            path += "?mallId=" + encode(activity.mallId()) + "&merchantId=" + encode(activity.merchantId());
        }
        return call(path, method, body, !"PUT".equals(method));
    }

    private JsonNode call(String path, String method, Map<String, ?> body, boolean allowMissing) {
        if (token.length() < 32 || token.chars().anyMatch(ch -> ch < 33 || ch > 126)) {
            throw unavailable();
        }
        HttpURLConnection connection = null;
        try {
            URI address = URI.create(base);
            if (address.getHost() == null || address.getRawUserInfo() != null || address.getRawQuery() != null
                    || address.getRawFragment() != null || !("http".equals(address.getScheme()) || "https".equals(address.getScheme()))) {
                throw unavailable();
            }
            connection = (HttpURLConnection) address.resolve(path).toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(3000);
            connection.setRequestMethod(method);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                byte[] payload = mapper.writeValueAsBytes(body);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(payload.length);
                try (var output = connection.getOutputStream()) {
                    output.write(payload);
                }
            }
            int status = connection.getResponseCode();
            if (status == 404 && allowMissing) {
                // 核心使用明确的业务错误码。路由未部署时仍按故障处理，避免误判发布结果。
                try (var input = connection.getErrorStream()) {
                    if (input != null && "E0039".equals(read(input.readNBytes(16385)).path("code").asText())) {
                        return null;
                    }
                }
                throw unavailable();
            }
            if (status == 409 || status == 400 || status == 403) {
                try (var input = connection.getErrorStream()) {
                    if (input != null) {
                        String code = read(input.readNBytes(16385)).path("code").asText();
                        if ("E0043".equals(code) && status == 403) {
                            throw new ShopSsoException(403, "SHOP_DAILY_CORE_DISABLED", "商城已停用，活动需重新排期");
                        }
                        if ("E0042".equals(code) || "E0041".equals(code) || "E0040".equals(code)
                                || "E0036".equals(code) || "E0044".equals(code) || "0002".equals(code)) {
                            throw new ShopSsoException(status, "SHOP_DAILY_CORE_REJECTED",
                                    "核心未接受此活动配置，请核对商品、价格及活动时段");
                        }
                    }
                }
                throw unavailable();
            }
            if (status != 200 && status != 201) {
                throw unavailable();
            }
            try (var input = connection.getInputStream()) {
                var envelope = read(input.readNBytes(16385));
                if (!"0000".equals(envelope.path("code").asText())) {
                    throw unavailable();
                }
                return envelope.path("data");
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw unavailable();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private JsonNode read(byte[] content) throws IOException {
        if (content.length > 16384) {
            throw unavailable();
        }
        JsonNode node = mapper.readTree(content);
        if (node == null) {
            throw unavailable();
        }
        return node;
    }

    private static Map<String, String> scope(ShopDailyActivity activity) {
        return Map.of("mallId", activity.mallId(), "merchantId", activity.merchantId());
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private static String activityId(JsonNode data) {
        String id = data.path("activityId").asText();
        if (!id.matches("[1-9][0-9]{0,23}")) {
            throw unavailable();
        }
        return id;
    }

    private static ShopSsoException unavailable() {
        return new ShopSsoException(503, "SHOP_DAILY_CORE_UNAVAILABLE", "拼团核心暂未确认处理结果，稍后重试");
    }
}
