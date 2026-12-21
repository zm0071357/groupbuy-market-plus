package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.shopsso.ShopSsoException;
import groupbuy.ops.domain.shopsso.ShopWorkspaceQueryPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** 通过受控网络读取核心服务按店铺隔离的业务视图。 */
@Component
public class CoreShopWorkspaceGateway implements ShopWorkspaceQueryPort {
    private final URI baseUrl;
    private final String adminToken;
    private final ObjectMapper mapper;

    public CoreShopWorkspaceGateway(@Value("${groupbuy.ops.core.base-url:}") String baseUrl,
                                    @Value("${groupbuy.ops.core.admin-token:}") String adminToken, ObjectMapper mapper) {
        this.baseUrl = configuredBase(baseUrl);
        this.adminToken = adminToken;
        this.mapper = mapper;
    }

    @Override
    public Page<Activity> activities(String mallId, String merchantId, int page, int size) {
        return read(path(mallId, merchantId) + pagination(page, size),
                mapper.getTypeFactory().constructParametricType(Page.class, Activity.class));
    }

    @Override
    public ActivityDetail activity(String mallId, String merchantId, long activityId, int page, int size) {
        return read(path(mallId, merchantId) + "/" + activityId + pagination(page, size),
                mapper.constructType(ActivityDetail.class));
    }

    @Override
    public TeamDetail team(String mallId, String merchantId, long activityId, String teamId, int page, int size) {
        return read(path(mallId, merchantId) + "/" + activityId + "/teams/" + encode(teamId) + pagination(page, size),
                mapper.constructType(TeamDetail.class));
    }

    private static String path(String mallId, String merchantId) {
        return "internal/ops/v1/shop-workspace/malls/" + encode(mallId)
                + "/merchants/" + encode(merchantId) + "/activities";
    }

    private static String pagination(int page, int size) {
        return "?page=" + page + "&size=" + size;
    }

    private static String encode(String part) {
        return URLEncoder.encode(part, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static URI configuredBase(String value) {
        try {
            URI uri = URI.create(value.endsWith("/") ? value : value + "/");
            if (uri.getHost() != null && uri.getRawUserInfo() == null && uri.getRawQuery() == null
                    && uri.getRawFragment() == null && ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // 实际请求按核心服务不可用处理。
        }
        return null;
    }

    private <T> T read(String path, JavaType type) {
        if (baseUrl == null || adminToken.isBlank()) {
            throw unavailable();
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) baseUrl.resolve(path).toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Authorization", "Bearer " + adminToken);
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(3000);
            int status = connection.getResponseCode();
            if (status == 404) {
                throw new ShopSsoException(404, "SHOP_RESOURCE_NOT_FOUND", "拼团记录不存在");
            }
            if (status != 200) {
                throw unavailable();
            }
            try (var input = connection.getInputStream()) {
                int maxBytes = 512 * 1024;
                byte[] content = input.readNBytes(maxBytes + 1);
                if (content.length > maxBytes) {
                    throw unavailable();
                }
                var response = mapper.readTree(content);
                if (response == null || !"0000".equals(response.path("code").textValue())
                        || !response.path("data").isObject()) {
                    throw unavailable();
                }
                return mapper.readerFor(type).readValue(response.path("data"));
            }
        } catch (IOException failure) {
            throw unavailable();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static ShopSsoException unavailable() {
        return new ShopSsoException(503, "SHOP_WORKSPACE_UNAVAILABLE", "拼团数据暂不可用，请稍后重试");
    }
}
