package groupbuy.ops.domain.mall.integration.model.valobj;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import java.net.URI;
import java.util.*;
import java.util.stream.Collectors;

/** 从基础地址生成五类商城查询配置，交易通知仍由开团请求绑定。 */
public final class StandardEndpointPlan {
    private StandardEndpointPlan() {}

    public enum Endpoint {
        AUTH("shop-auth","/shop/authorize"), PROFILE("shop-profile","/shop/profile"),
        SEARCH("sku-search","/sku/search"), VERIFY("sku-verify","/sku/verify"),
        CUSTOMER("customer-eligibility","/customer/eligibility");

        public final String key, path;
        Endpoint(String key, String path) { this.key = key; this.path = path; }
    }

    /** AUTO 仅在地址不变时保留旧凭证，REPLACE 表示提交时必须提供新凭证。 */
    public record Change(boolean bearerEnabled, String credentialAction) {}
    public record Draft(String version, String revision, String baseUrl, boolean includeCustomer,
                        boolean enableGlobalBearer, Map<String, Change> endpoints) {
        /** 对路径做严格校验，避免拼接时改变主机或丢失网关前缀。 */
        public String checkedBase() {
            if (!"v1".equals(version) || baseUrl == null || baseUrl.length() > 1024 || endpoints == null
                    || revision == null || !revision.matches("0|[1-9][0-9]{0,18}")) throw invalid();
            try {
                Long.parseLong(revision);
                URI uri = URI.create(baseUrl);
                if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                        || uri.getPort() == 0 || uri.getPort() > 65535 || uri.getRawQuery() != null
                        || uri.getRawFragment() != null || !uri.getRawPath().matches("(?:/[A-Za-z0-9._-]+)*/?")
                        || !uri.normalize().equals(uri)) throw invalid();
            } catch (IllegalArgumentException bad) { throw invalid(); }
            var expected = Arrays.stream(Endpoint.values()).filter(e -> includeCustomer || e != Endpoint.CUSTOMER)
                    .map(e -> e.key).collect(Collectors.toSet());
            if (!endpoints.keySet().equals(expected)) throw invalid();
            for (Change change : endpoints.values()) {
                if (change == null || !("AUTO".equals(change.credentialAction())
                        || "REPLACE".equals(change.credentialAction()))) throw invalid();
            }
            return baseUrl.endsWith("/") ? baseUrl.substring(0,baseUrl.length()-1) : baseUrl;
        }

        /** 禁止向未选择的路由写入凭证，且不得把预览动作当成实际令牌。 */
        public void checkCredentials(Map<String,String> credentials) {
            var expected = endpoints.entrySet().stream().filter(e -> "REPLACE".equals(e.getValue().credentialAction()))
                    .map(Map.Entry::getKey).collect(Collectors.toSet());
            if (!expected.equals(credentials.keySet())) throw invalid();
            for (String token : credentials.values()) {
                if (token == null || token.length() < 32 || token.length() > 512
                        || !token.matches("[A-Za-z0-9._~+/-]+=*")) throw invalid();
            }
        }
    }

    public record Stored(String url, boolean enabled, boolean credential) {}
    public record Item(String endpoint, String currentUrl, String proposedUrl, boolean bearerEnabled,
                       boolean credentialConfigured, boolean allowed, boolean effectiveBearer,
                       String credentialAction, List<String> issues) {}
    public record View(String revision, boolean globalEnabled, List<Item> items, boolean canApply,
                       String suggestedCallbackUrl, String template) {}

    /** 既有资格服务未选中时保持不变，开启全局认证仍须检查它。 */
    public static Item evaluate(Endpoint key, Stored stored, String address, Change change,
                                boolean global, boolean allowed) {
        boolean enabled = change == null ? stored.enabled() : change.bearerEnabled();
        boolean effective = enabled || global;
        String action = change == null ? "KEEP" : change.credentialAction();
        List<String> issues = new ArrayList<>();
        if (change != null) {
            if (address.length() > 1024) issues.add("INVALID_URL");
            else if (!allowed) issues.add("URL_NOT_ALLOWED");
            boolean retained = address.equals(stored.url()) && stored.credential();
            if (effective && !retained && !"REPLACE".equals(action)) issues.add("CREDENTIAL_REQUIRED");
        } else if (global && stored.url() != null && !stored.credential()) {
            issues.add("GLOBAL_CREDENTIAL_MISSING");
        }
        return new Item(key.key,stored.url(),address,enabled,stored.credential(),allowed,effective,action,List.copyOf(issues));
    }

    private static MerchantException invalid() {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER,"请检查基础地址、端点选择和凭证设置");
    }
}
