package groupbuy.ops.infrastructure.gateway;

import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.mall.operations.adapter.port.MallShopDirectoryPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.infrastructure.adapter.repository.MallShopDirectoryConfigurationStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 查询已关联店铺当前的商城资料，校验回包字段及请求范围。 */
@Slf4j
@Component
public class MallShopDirectoryGateway implements MallShopDirectoryPort {
    @jakarta.annotation.Resource
    private DeveloperLogRepository calls;

    private static final int MAX_SHOPS = 100;
    private static final int MAX_RESPONSE_BYTES = 128 * 1024;
    private final MallShopDirectoryConfigurationStore configurations;
    private final ObjectMapper mapper;

    public MallShopDirectoryGateway(MallShopDirectoryConfigurationStore configurations, ObjectMapper mapper) {
        this.configurations = configurations;
        this.mapper = mapper;
    }

    @Override
    public Map<String, ShopMetadata> lookup(String mallId, List<String> externalShopIds) {
        return MallServiceCalls.measure(calls, mallId, "SHOP_PROFILE", () -> lookupFromMall(mallId, externalShopIds));
    }

    private Map<String, ShopMetadata> lookupFromMall(String mallId, List<String> externalShopIds) {
        if (externalShopIds.isEmpty()) {
            return Map.of();
        }
        if (externalShopIds.size() > MAX_SHOPS
                || externalShopIds.stream().anyMatch(id -> !ShopAuthorization.validValue(id))) {
            throw MallShopDirectoryPort.unavailable();
        }
        Set<String> requested = new LinkedHashSet<>(externalShopIds);
        try {
            var target = configurations.destination(mallId);
            var data = MallHttpsJsonClient.post(mapper, target.uri(), target.credential(),
                    Map.of("mallId", mallId, "externalShopIds", requested), MAX_RESPONSE_BYTES);
            return parse(data, requested);
        } catch (IOException | DataAccessException failure) {
            log.warn("商城店铺资料服务暂不可用 mallId={} reason={}", mallId, failure.getClass().getSimpleName());
            throw MallShopDirectoryPort.unavailable();
        }
    }

    static Map<String, ShopMetadata> parse(JsonNode data, Set<String> requested) {
        var items = data.path("items");
        if (!items.isArray() || items.size() > requested.size()) {
            throw MallShopDirectoryPort.unavailable();
        }
        Map<String, ShopMetadata> results = new LinkedHashMap<>();
        for (var item : items) {
            String shopId = item.path("externalShopId").textValue();
            String name = item.path("shopName").textValue();
            String eligibility = item.path("shopEligibility").textValue();
            if (shopId == null || !requested.contains(shopId) || results.containsKey(shopId) || !validName(name)
                    || (!"ACTIVE".equals(eligibility) && !"SUSPENDED".equals(eligibility))) {
                throw MallShopDirectoryPort.unavailable();
            }
            results.put(shopId, new ShopMetadata(name, eligibility));
        }
        return Map.copyOf(results);
    }

    private static boolean validName(String name) {
        return name != null && !name.isBlank() && name.codePointCount(0, name.length()) <= 128
                && name.codePoints().noneMatch(ch -> Character.isISOControl(ch) || ch >= 0xD800 && ch <= 0xDFFF);
    }
}
