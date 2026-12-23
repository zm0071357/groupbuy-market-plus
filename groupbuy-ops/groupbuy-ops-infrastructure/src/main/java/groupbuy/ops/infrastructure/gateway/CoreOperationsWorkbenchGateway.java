package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.workbench.CoreWorkbenchPort;
import groupbuy.ops.domain.workbench.WorkbenchFilter;
import groupbuy.ops.domain.workbench.WorkbenchViews.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.StringJoiner;

/** 使用核心管理凭证查询受商城约束的组队、订单及店铺统计。 */
@Component
public class CoreOperationsWorkbenchGateway implements CoreWorkbenchPort {
    private final URI base;
    private final String token;
    private final ObjectMapper mapper;

    public CoreOperationsWorkbenchGateway(@Value("${groupbuy.ops.core.base-url:}") String base,
            @Value("${groupbuy.ops.core.admin-token:}") String token, ObjectMapper mapper) {
        this.base = parseBase(base);
        this.token = token;
        this.mapper = mapper;
    }

    @Override
    public Page<Order> orders(String mallId, WorkbenchFilter filter) {
        return request(mallId, "orders?" + query(filter), null,
                mapper.getTypeFactory().constructParametricType(Page.class, Order.class));
    }

    @Override
    public Page<Team> teams(String mallId, WorkbenchFilter filter) {
        return request(mallId, "teams?" + query(filter), null,
                mapper.getTypeFactory().constructParametricType(Page.class, Team.class));
    }

    @Override
    public TeamStatistics teamStatistics(String mallId, WorkbenchFilter filter) {
        var params = new StringJoiner("&");
        put(params, "merchantId", filter.merchantId());
        put(params, "activityId", filter.activityId());
        put(params, "teamId", filter.teamId());
        put(params, "from", filter.from());
        put(params, "to", filter.to());
        return request(mallId, "team-statistics?" + params, null, mapper.constructType(TeamStatistics.class));
    }

    @Override
    public List<ShopCounts> shopCounts(String mallId, List<String> merchantIds) {
        if (merchantIds.isEmpty()) {
            return List.of();
        }
        return request(mallId, "shop-counts", merchantIds,
                mapper.getTypeFactory().constructCollectionType(List.class, ShopCounts.class));
    }

    private <T> T request(String mallId, String resource, List<String> shopIds, JavaType type) {
        if (base == null || token.length() < 32 || token.chars().anyMatch(ch -> ch < 33 || ch > 126)) {
            throw ShopSsoException.workspaceUnavailable();
        }
        HttpURLConnection connection = null;
        try {
            String path = "internal/ops/v1/operations/" + encode(mallId) + "/" + resource;
            connection = (HttpURLConnection) base.resolve(path).toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(3000);
            if (shopIds != null) {
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                try (var output = connection.getOutputStream()) {
                    mapper.writeValue(output, shopIds);
                }
            }
            int status = connection.getResponseCode();
            if (status == 400) {
                throw WorkbenchFilter.invalid();
            }
            if (status != 200) {
                throw ShopSsoException.workspaceUnavailable();
            }
            try (var stream = connection.getInputStream()) {
                byte[] content = stream.readNBytes(524289);
                if (content.length > 524288) {
                    throw ShopSsoException.workspaceUnavailable();
                }
                var response = mapper.readTree(content);
                if (response == null || !"0000".equals(response.path("code").asText()) || response.path("data").isMissingNode()
                        || response.path("data").isNull()) {
                    throw ShopSsoException.workspaceUnavailable();
                }
                return mapper.readerFor(type).readValue(response.path("data"));
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw ShopSsoException.workspaceUnavailable();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String query(WorkbenchFilter filter) {
        var result = new StringJoiner("&");
        put(result, "merchantId", filter.merchantId());
        put(result, "activityId", filter.activityId());
        put(result, "teamId", filter.teamId());
        put(result, "outTradeNo", filter.outTradeNo());
        put(result, "status", filter.status());
        put(result, "from", filter.from());
        put(result, "to", filter.to());
        put(result, "page", filter.page());
        put(result, "size", filter.size());
        return result.toString();
    }

    private static void put(StringJoiner result, String field, Object value) {
        if (value != null) {
            result.add(field + "=" + encode(value.toString()));
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static URI parseBase(String value) {
        try {
            URI uri = URI.create(value.endsWith("/") ? value : value + "/");
            if (uri.getHost() != null && uri.getRawUserInfo() == null && uri.getRawQuery() == null
                    && uri.getRawFragment() == null && ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // 留给实际查询返回核心暂不可用。
        }
        return null;
    }
}
