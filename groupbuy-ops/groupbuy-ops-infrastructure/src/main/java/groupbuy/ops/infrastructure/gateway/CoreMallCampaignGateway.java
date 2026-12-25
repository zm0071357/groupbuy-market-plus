package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import groupbuy.ops.domain.activity.campaign.adapter.port.ICampaignCorePort;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 大促发布和店铺商品目录使用核心服务的可信管理入口。 */
@Component
public class CoreMallCampaignGateway implements ICampaignCorePort {
    private static final String BASE_PATH = "admin/group-buy/campaign-products/";
    private static final Set<String> REJECTIONS = Set.of("0002", "E0036", "E0040", "E0041", "E0042", "E0043");
    private final URI baseUrl;
    private final String token;
    private final ObjectMapper mapper;

    public CoreMallCampaignGateway(@Value("${groupbuy.ops.core.base-url:}") String url,
                                   @Value("${groupbuy.ops.core.admin-token:}") String token,
                                   ObjectMapper mapper) {
        this.baseUrl = validatedBaseUrl(url);
        this.token = token;
        this.mapper = mapper;
    }

    @Override
    public List<Product> products(String mallId, String merchantId, long after, int limit) {
        JsonNode envelope = call("GET", BASE_PATH + "catalog?mallId=" + encode(mallId) + "&merchantId="
                + encode(merchantId) + "&afterId=" + after + "&limit=" + limit, null);
        JsonNode products = envelope.path("data");
        if (!success(envelope) || !products.isArray()) {
            throw unavailable();
        }
        List<Product> result = new ArrayList<>();
        for (JsonNode product : products) {
            result.add(new Product(product.path("id").asText(), product.path("goodsId").asText(),
                    product.path("name").asText(), product.path("originalPrice").decimalValue()));
        }
        return List.copyOf(result);
    }

    @Override
    public void preview(Campaign campaign, String merchantId, Offer offer) {
        JsonNode result = call("POST", BASE_PATH + "1/preview", request(campaign, merchantId, offer));
        String code = result.path("code").asText();
        // 允许有旧活动的商品提前报名，最终售卖冲突在开场时确认。
        if ("E0042".equals(code) || success(result)) {
            return;
        }
        if (REJECTIONS.contains(code)) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, reason(result));
        }
        throw unavailable();
    }

    @Override
    public Published publish(Campaign campaign, Submission submission) {
        try {
            JsonNode result = call("PUT", BASE_PATH + submission.id(), request(campaign, submission.merchantId(), submission.offer()));
            JsonNode id = result.path("data").path("activityId");
            if (success(result) && id.asLong() > 0) {
                return new Published(id.asLong(), null, false);
            }
            if (REJECTIONS.contains(result.path("code").asText())) {
                return new Published(null, reason(result), false);
            }
        } catch (MerchantException unavailable) {
            return new Published(null, "发布服务暂不可用", true);
        }
        return new Published(null, "发布结果暂未确认", true);
    }

    @Override
    public void offline(long submissionId) {
        offline(submissionId, false);
    }

    @Override
    public void offline(long submissionId, boolean platformTakedown) {
        String suffix = platformTakedown ? "/offline?platformTakedown=true" : "/offline";
        if (!success(call("POST", BASE_PATH + submissionId + suffix, null))) {
            throw unavailable();
        }
    }

    private Publication request(Campaign campaign, String merchantId, Offer offer) {
        String play = offer.play() == Play.TIERED ? "LADDER" : offer.play().name();
        List<PriceTier> tiers = offer.tiers().stream()
                .map(tier -> new PriceTier(tier.people(), tier.strategy(), tier.amount(), tier.threshold(),
                        tier.minimumRealPaidCount())).toList();
        var rules = campaign.draft().rules();
        boolean oldBringsNew = offer.play() == Play.OLD_BRINGS_NEW;
        return new Publication(campaign.mallId(), merchantId, offer.goodsId(), campaign.draft().name(),
                campaign.draft().startAt(), campaign.draft().endAt(), offer.validMinutes(), play, tiers,
                oldBringsNew ? rules.customerNewDays() : null, oldBringsNew ? rules.customerMaxCompletedOrders() : null,
                rules.requiredAudienceTagId(), rules.requiredAudienceTagIds(), rules.audienceTagMatchMode());
    }

    private JsonNode call(String method, String path, Object payload) {
        if (baseUrl == null || token.length() < 32 || token.chars().anyMatch(ch -> ch < 33 || ch > 126)) {
            throw unavailable();
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) baseUrl.resolve(path).toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(3000);
            connection.setRequestMethod(method);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            if (payload != null) {
                byte[] request = mapper.writeValueAsBytes(payload);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(request.length);
                try (var output = connection.getOutputStream()) {
                    output.write(request);
                }
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw unavailable();
            }
            try (var input = connection.getInputStream()) {
                int maxBytes = 128 * 1024;
                byte[] data = input.readNBytes(maxBytes + 1);
                JsonNode result = data.length > maxBytes ? null : mapper.readTree(data);
                if (result == null || !result.path("code").isTextual()) {
                    throw unavailable();
                }
                return result;
            }
        } catch (IOException e) {
            throw unavailable();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static URI validatedBaseUrl(String text) {
        if (text.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(text.endsWith("/") ? text : text + "/");
            if (uri.getHost() != null && uri.getRawUserInfo() == null && uri.getRawQuery() == null
                    && uri.getRawFragment() == null && List.of("http", "https").contains(uri.getScheme())) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // 初始化时保留服务可用性，实际请求按核心不可用处理。
        }
        return null;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static boolean success(JsonNode response) {
        return "0000".equals(response.path("code").asText());
    }

    private static String reason(JsonNode response) {
        String info = response.path("info").asText("商品不符合大促生效条件");
        return info.substring(0, Math.min(info.length(), 500));
    }

    private static MerchantException unavailable() {
        return new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "暂时无法访问拼团核心服务");
    }

    private record Publication(String mallId, String merchantId, String goodsId, String name, Instant startTime,
                               Instant endTime, int validMinutes, String playType, List<PriceTier> tiers,
                               @JsonInclude(JsonInclude.Include.NON_NULL) Integer customerNewDays,
                               @JsonInclude(JsonInclude.Include.NON_NULL) Integer customerMaxCompletedOrders,
                               @JsonInclude(JsonInclude.Include.NON_NULL) String requiredAudienceTagId,
                               List<String> requiredAudienceTagIds, String audienceTagMatchMode) {}
    private record PriceTier(int targetCount, Strategy strategy, BigDecimal value, BigDecimal threshold,
                             Integer minimumRealPaidCount) {}
}
