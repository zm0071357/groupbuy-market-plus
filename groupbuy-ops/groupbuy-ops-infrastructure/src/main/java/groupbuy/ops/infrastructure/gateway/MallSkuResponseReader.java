package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort.Page;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort.Sku;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort.Verification;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort.unavailable;

/** 解码商城商品事实，拒绝超范围、重复或语义不完整的响应。 */
final class MallSkuResponseReader {
    static final Pattern SKU_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,31}");
    private static final Set<String> ITEM_STATES = Set.of("SELLABLE", "OFF_SHELF", "NOT_FOUND", "OUT_OF_SCOPE", "RETRY");
    private static final Set<String> PLAY_TYPES = Set.of("ORDINARY", "LADDER", "OLD_BRINGS_NEW", "SKIP_GROUP");
    private static final BigDecimal MAX_MONEY = new BigDecimal("999999.99");
    private final ObjectReader reader;

    MallSkuResponseReader(ObjectMapper mapper) {
        reader = mapper.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    Page search(byte[] response, int limit) {
        JsonNode data = data(response);
        List<Sku> items = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode node : items(data, limit)) {
            Sku item = sku(node);
            if (!"SELLABLE".equals(item.status()) || !seen.add(item.skuId())) {
                throw unavailable();
            }
            items.add(item);
        }
        return new Page(List.copyOf(items), optionalText(data, "nextCursor", 256));
    }

    Verification verify(byte[] response, List<String> skuIds) {
        JsonNode data = data(response);
        String eligibility = text(data, "shopEligibility", 16);
        if (!"ACTIVE".equals(eligibility) && !"SUSPENDED".equals(eligibility)) {
            throw unavailable();
        }
        Instant changedAt;
        try {
            changedAt = Instant.parse(text(data, "shopEligibilityChangedAt", 35));
        } catch (DateTimeParseException exception) {
            throw unavailable();
        }
        var found = new HashMap<String, Sku>();
        Set<String> requested = Set.copyOf(skuIds);
        for (JsonNode node : items(data, skuIds.size())) {
            Sku item = sku(node);
            if (!requested.contains(item.skuId()) || found.putIfAbsent(item.skuId(), item) != null) {
                throw unavailable();
            }
        }
        // 商城缺失某个结果时，只将对应 SKU 按暂时无法复核处理。
        List<Sku> items = skuIds.stream().map(skuId -> {
            Sku item = found.get(skuId);
            return item == null ? unavailableSku(skuId, "RETRY") : item;
        }).toList();
        return new Verification(eligibility, items, playTypes(data.get("allowedPlayTypes")),
                decimal(data, "minimumDiscountRatio", BigDecimal.ONE, 6),
                money(data, "maximumDiscountAmount"), changedAt);
    }

    private JsonNode data(byte[] response) {
        try {
            JsonNode root = reader.readTree(response);
            if (root == null || !"0000".equals(root.path("code").textValue()) || !root.path("data").isObject()) {
                throw unavailable();
            }
            return root.path("data");
        } catch (IOException failure) {
            throw unavailable();
        }
    }

    private static JsonNode items(JsonNode data, int limit) {
        JsonNode items = data.path("items");
        if (!items.isArray() || items.size() > limit) {
            throw unavailable();
        }
        return items;
    }

    private static Sku sku(JsonNode item) {
        String skuId = text(item, "skuId", 32);
        String status = text(item, "status", 24);
        if (!SKU_ID.matcher(skuId).matches() || !ITEM_STATES.contains(status)) {
            throw unavailable();
        }
        if (!"SELLABLE".equals(status)) {
            return unavailableSku(skuId, status);
        }
        BigDecimal price = money(item, "originalPrice");
        if (price == null || price.signum() == 0) {
            throw unavailable();
        }
        return new Sku(skuId, text(item, "name", 128), optionalText(item, "specification", 128),
                image(item), price, status);
    }

    private static Sku unavailableSku(String skuId, String status) {
        return new Sku(skuId, null, null, null, null, status);
    }

    private static String image(JsonNode item) {
        String value = optionalText(item, "imageUrl", 1024);
        if (value != null) {
            try {
                URI uri = URI.create(value);
                if ("https".equals(uri.getScheme()) && uri.getHost() != null && uri.getRawUserInfo() == null) {
                    return value;
                }
            } catch (IllegalArgumentException ignored) {
                // 图片仅用于展示，无效地址省略。
            }
        }
        return null;
    }

    private static List<String> playTypes(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isArray() || node.size() > PLAY_TYPES.size()) {
            throw unavailable();
        }
        List<String> types = new ArrayList<>();
        for (JsonNode value : node) {
            String type = value.textValue();
            if (type == null || !PLAY_TYPES.contains(type) || types.contains(type)) {
                throw unavailable();
            }
            types.add(type);
        }
        return List.copyOf(types);
    }

    private static BigDecimal money(JsonNode node, String field) {
        BigDecimal value = decimal(node, field, MAX_MONEY, 2);
        return value == null ? null : value.setScale(2);
    }

    private static BigDecimal decimal(JsonNode node, String field, BigDecimal maximum, int scale) {
        JsonNode raw = node.path(field);
        if (raw.isMissingNode() || raw.isNull()) {
            return null;
        }
        String text = raw.asText();
        if ((!raw.isNumber() && !raw.isTextual()) || text.length() > 24) {
            throw unavailable();
        }
        try {
            BigDecimal value = new BigDecimal(text);
            if (value.signum() < 0 || value.compareTo(maximum) > 0 || value.stripTrailingZeros().scale() > scale) {
                throw unavailable();
            }
            return value;
        } catch (NumberFormatException | ArithmeticException invalid) {
            throw unavailable();
        }
    }

    private static String text(JsonNode node, String field, int maximum) {
        String value = optionalText(node, field, maximum);
        if (value == null || value.isBlank()) {
            throw unavailable();
        }
        return value;
    }

    private static String optionalText(JsonNode node, String field, int maximum) {
        JsonNode raw = node.path(field);
        if (raw.isMissingNode() || raw.isNull()) {
            return null;
        }
        String value = raw.textValue();
        if (value == null || value.codePointCount(0, value.length()) > maximum
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw unavailable();
        }
        return value;
    }
}
