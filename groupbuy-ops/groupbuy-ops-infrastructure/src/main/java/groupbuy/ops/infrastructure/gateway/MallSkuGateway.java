package groupbuy.ops.infrastructure.gateway;

import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.CallObservation;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.infrastructure.adapter.repository.MallSkuConfigurationStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.net.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/** 调用商城单店 SKU 搜索和批量复核接口。 */
@Slf4j
@Component
public class MallSkuGateway implements ShopSkuPort {
    @jakarta.annotation.Resource
    private DeveloperLogRepository calls;

    private static final int MAX_ITEMS = 100;
    private static final int MAX_RESPONSE_BYTES = 512 * 1024;
    private final MallSkuConfigurationStore configurations;
    private final ObjectMapper mapper;
    private final MallSkuResponseReader responses;

    public MallSkuGateway(MallSkuConfigurationStore configurations, ObjectMapper mapper) {
        this.configurations = configurations;
        this.mapper = mapper;
        this.responses = new MallSkuResponseReader(mapper);
    }

    @Override
    public Page search(String mallId, String externalShopId, String keyword, String cursor, int limit) {
        return MallServiceCalls.measure(calls, mallId, "SKU_SEARCH", () -> searchFromMall(mallId, externalShopId, keyword, cursor, limit));
    }

    private Page searchFromMall(String mallId, String externalShopId, String keyword, String cursor, int limit) {
        if (limit < 1 || limit > MAX_ITEMS || !within(keyword, 64) || !within(cursor, 256)) {
            throw invalidRequest();
        }
        return responses.search(post(mallId, false, new SearchRequest(mallId, externalShopId, keyword, cursor, limit)),
                limit);
    }

    @Override
    public Verification verify(String mallId, String externalShopId, List<String> skuIds) {
        return MallServiceCalls.measure(calls, mallId, "SKU_VERIFY", () -> verifyFromMall(mallId, externalShopId, skuIds));
    }

    private Verification verifyFromMall(String mallId, String externalShopId, List<String> skuIds) {
        if (skuIds == null || skuIds.isEmpty() || skuIds.size() > MAX_ITEMS
                || skuIds.stream().anyMatch(id -> id == null || !MallSkuResponseReader.SKU_ID.matcher(id).matches())
                || new HashSet<>(skuIds).size() != skuIds.size()) {
            throw invalidRequest();
        }
        return responses.verify(post(mallId, true, new VerifyRequest(mallId, externalShopId, skuIds)), skuIds);
    }

    @Override
    public Optional<Verification> verifyIfConfigured(String mallId, String externalShopId, List<String> skuIds) {
        if (configurations.findView(mallId).filter(view -> view.verifyUrl() != null).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(verify(mallId, externalShopId, skuIds));
    }

    private byte[] post(String mallId, boolean verify, Object request) {
        var destination = configurations.destination(mallId, verify);
        HttpsURLConnection connection = null;
        try {
            byte[] body = mapper.writeValueAsBytes(request);
            connection = (HttpsURLConnection) destination.uri().toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(2000);
            connection.setRequestMethod("POST");
            if (destination.credential() != null) {
                connection.setRequestProperty("Authorization", "Bearer " + destination.credential());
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
                log.warn("商城商品服务拒绝请求，mallId={}, verify={}, status={}", mallId, verify, status);
                throw ShopSkuPort.unavailable();
            }
            try (var response = connection.getInputStream()) {
                byte[] bytes = response.readNBytes(MAX_RESPONSE_BYTES + 1);
                if (bytes.length > MAX_RESPONSE_BYTES) {
                    throw ShopSkuPort.unavailable();
                }
                return bytes;
            }
        } catch (IOException failure) {
            CallObservation.networkError(failure instanceof java.io.InterruptedIOException);
            log.warn("商城商品服务连接失败，mallId={}, verify={}, cause={}", mallId, verify,
                    failure.getClass().getSimpleName());
            throw ShopSkuPort.unavailable();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static boolean within(String value, int max) {
        return value == null || (value.codePointCount(0, value.length()) <= max
                && value.codePoints().noneMatch(Character::isISOControl));
    }

    private static ShopSsoException invalidRequest() {
        return new ShopSsoException(400, "SHOP_SKU_INVALID_REQUEST", "商品查询参数无效");
    }

    private record SearchRequest(String mallId, String externalShopId, String keyword, String cursor, int limit) {}

    private record VerifyRequest(String mallId, String externalShopId, List<String> skuIds) {}
}
