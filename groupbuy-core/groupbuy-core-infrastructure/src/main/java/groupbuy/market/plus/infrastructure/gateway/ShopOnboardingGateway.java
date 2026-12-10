package groupbuy.market.plus.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingRelayResultVO;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingRelayResultVO.ApplicationVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.util.Set;

/** 使用受控服务凭证调用开放平台的商铺入驻接口。 */
@Component
public class ShopOnboardingGateway {

    private static final String BASE = "internal/mall/v1/shop-onboarding/applications";
    private static final int MAX_BYTES = 24 * 1024;
    private static final Set<Integer> CONTRACT_STATUS = Set.of(200, 201, 400, 403, 404, 409);

    @Resource
    private ObjectMapper mapper;
    @Value("${GROUPBUY_SHOP_OPS_BASE_URL:}")
    private String opsUrl;
    @Value("${GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN:}")
    private String serviceToken;

    /** 转发申请操作并保留预期的业务响应。 */
    public ShopOnboardingRelayResultVO exchange(String mallId, String suffix, String method, String key, Object details) {
        HttpURLConnection connection = null;
        try {
            URI base = URI.create(opsUrl.endsWith("/") ? opsUrl : opsUrl + "/");
            if (!("http".equals(base.getScheme()) || "https".equals(base.getScheme())) || base.getHost() == null
                    || base.getRawUserInfo() != null || base.getRawQuery() != null || base.getRawFragment() != null
                    || serviceToken.length() < 32 || !serviceToken.chars().allMatch(ch -> ch >= 33 && ch <= 126)) {
                return unavailable();
            }
            connection = (HttpURLConnection) base.resolve(BASE + suffix).toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(2_000);
            connection.setReadTimeout(5_000);
            connection.setRequestMethod(method);
            connection.setRequestProperty("Authorization", "Bearer " + serviceToken);
            connection.setRequestProperty("X-Mall-Id", mallId);
            connection.setRequestProperty("Accept", "application/json");
            if (key != null) {
                connection.setRequestProperty("Idempotency-Key", key);
            }
            if (details != null) {
                byte[] body = mapper.writeValueAsBytes(details);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(body.length);
                try (var output = connection.getOutputStream()) {
                    output.write(body);
                }
            }
            int status = connection.getResponseCode();
            if (!CONTRACT_STATUS.contains(status)) {
                return unavailable();
            }
            try (var input = status < 300 ? connection.getInputStream() : connection.getErrorStream()) {
                if (input == null) return unavailable();
                byte[] bytes = input.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) return unavailable();
                var root = mapper.readTree(bytes);
                if (root == null || !root.path("code").isTextual() || !root.path("info").isTextual()) {
                    return unavailable();
                }
                ApplicationVO data = null;
                if (status < 300) {
                    if (!"0000".equals(root.path("code").asText()) || !root.path("data").isObject()) {
                        return unavailable();
                    }
                    data = mapper.treeToValue(root.get("data"), ApplicationVO.class);
                    if (data.applicationId() < 1 || !mallId.equals(data.mallId())) {
                        return unavailable();
                    }
                }
                return new ShopOnboardingRelayResultVO(status, root.path("code").asText(), root.path("info").asText(), data);
            }
        } catch (IllegalArgumentException | IOException failure) {
            return unavailable();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static ShopOnboardingRelayResultVO unavailable() {
        return new ShopOnboardingRelayResultVO(502, ResponseCodeEnum.E0055.getCode(), ResponseCodeEnum.E0055.getInfo(), null);
    }
}
