package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.model.valobj.StandardEndpointPlan;
import groupbuy.ops.domain.mall.integration.model.valobj.StandardEndpointPlan.*;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;
import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 同一商城锁内复核权限和版本，复用各端点既有保存语义。 */
@Service
@RequiredArgsConstructor
public class MallSdkConfigurationCase {
    private final DeveloperMallService permissions;
    private final IDeveloperMallRepository malls;
    private final MallBearerPolicyCase policy;
    private final ShopAuthorizationConfigurationCase auth;
    private final MallShopDirectoryConfigurationCase shops;
    private final MallSkuConfigurationCase sku;
    private final MallCustomerProfileConfigurationCase customers;

    /** 读取无明文的商城配置快照。 */
    public View snapshot(long actor, String id) {
        return malls.withLockedMall(id, mall -> {
            permissions.requirePermission(id, actor, CONFIGURATION);
            return assess(id, null, null);
        });
    }

    /** 仅执行本地策略检查，不发出商城请求。 */
    public View preview(long actor, String id, Draft draft) {
        return malls.withLockedMall(id, mall -> {
            permissions.requirePermission(id, actor, CONFIGURATION);
            return assess(id, draft, draft.checkedBase());
        });
    }

    /** 一次事务提交，保存中不再递归获取商城锁。 */
    public View apply(long actor, String id, Draft draft, Map<String,String> credentials) {
        return malls.withLockedMall(id, mall -> {
            permissions.requirePermission(id, actor, CONFIGURATION);
            String base = draft.checkedBase();
            draft.checkCredentials(credentials);
            View preview = assess(id, draft, base);
            if (!preview.canApply()) throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER,
                    "请重新预览并处理未获准地址或缺少的凭证");
            var changes = draft.endpoints();
            auth.save(id,base + Endpoint.AUTH.path,credentials.get(Endpoint.AUTH.key),changes.get(Endpoint.AUTH.key).bearerEnabled());
            shops.save(id,base + Endpoint.PROFILE.path,credentials.get(Endpoint.PROFILE.key),changes.get(Endpoint.PROFILE.key).bearerEnabled());
            sku.save(id,base + Endpoint.SEARCH.path,base + Endpoint.VERIFY.path,null,credentials.get(Endpoint.SEARCH.key),
                    credentials.get(Endpoint.VERIFY.key),changes.get(Endpoint.SEARCH.key).bearerEnabled(),
                    changes.get(Endpoint.VERIFY.key).bearerEnabled());
            if (draft.includeCustomer()) customers.save(id,base + Endpoint.CUSTOMER.path,
                    credentials.get(Endpoint.CUSTOMER.key),changes.get(Endpoint.CUSTOMER.key).bearerEnabled());
            // 所有目标配置写入后再检查全局认证，避免用旧地址误判缺少凭证。
            if (draft.enableGlobalBearer()) policy.save(id,true);
            malls.advanceServiceConfigRevision(id,Long.parseLong(draft.revision()));
            View saved = assess(id,null,base);
            return new View(saved.revision(),saved.globalEnabled(),saved.items(),false,saved.suggestedCallbackUrl(),
                    template(id,base,saved.items(),saved.globalEnabled(),changes.keySet()));
        });
    }

    private View assess(String id, Draft draft, String base) {
        String revision = Long.toString(malls.serviceConfigRevision(id));
        if (draft != null && !revision.equals(draft.revision())) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT,"配置已更新，请刷新并重新预览");
        }
        boolean global = policy.isGlobalEnabled(id) || (draft != null && draft.enableGlobalBearer());
        var grant = auth.get(id);
        var directory = shops.get(id);
        var product = sku.get(id);
        var user = customers.get(id);
        Map<Endpoint,Stored> current = Map.of(
                Endpoint.AUTH,new Stored(grant.verificationUrl(),grant.bearerEnabled(),grant.credentialConfigured()),
                Endpoint.PROFILE,new Stored(directory.directoryUrl(),directory.bearerEnabled(),directory.credentialConfigured()),
                Endpoint.SEARCH,new Stored(product.searchUrl(),product.searchBearerEnabled(),product.searchCredentialConfigured()),
                Endpoint.VERIFY,new Stored(product.verifyUrl(),product.verifyBearerEnabled(),product.verifyCredentialConfigured()),
                Endpoint.CUSTOMER,new Stored(user.profileUrl(),user.bearerEnabled(),user.credentialConfigured()));
        List<Item> items = new ArrayList<>();
        for (Endpoint e : Endpoint.values()) {
            Change change = draft == null ? null : draft.endpoints().get(e.key);
            String address = change == null ? current.get(e).url() : base + e.path;
            boolean allowed = address != null && switch (e) {
                case AUTH -> auth.allowsAddress(id,address);
                case PROFILE -> shops.allowsAddress(id,address);
                case SEARCH, VERIFY -> sku.allowsAddress(id,address);
                case CUSTOMER -> customers.allowsAddress(id,address);
            };
            items.add(StandardEndpointPlan.evaluate(e,current.get(e),address,change,global,allowed));
        }
        boolean valid = draft != null && items.stream().allMatch(i -> i.issues().isEmpty());
        return new View(revision,global,List.copyOf(items),valid,base == null ? null : base + "/trade/notify",
                null);
    }

    /** 只导出本次基础地址覆盖的配置，不把其他微服务的地址或凭证带进模板。 */
    private String template(String id, String base, List<Item> items, boolean global, Set<String> chosen) {
        List<Item> selected = items.stream().filter(item -> chosen.contains(item.endpoint())).toList();
        String names = selected.stream().map(Item::endpoint).collect(Collectors.joining(", "));
        StringBuilder yaml = new StringBuilder("groupbuy:\n  enabled: true\n  mall-id: \"").append(id)
                .append("\"\n  client:\n    platform-base-url: ${GROUPBUY_PLATFORM_URL}\n    api-key: ${GROUPBUY_API_KEY}\n")
                .append("  receiver:\n    enabled: true\n    public-base-url: \"").append(base)
                .append("\"\n    path-prefix: \"").append(java.net.URI.create(base).getRawPath())
                .append("\"\n    enabled-endpoints: [").append(names).append(", trade-notify]\n")
                .append("    global-bearer: ").append(global).append("\n    bearer-enabled:\n");
        for (Item item : selected) yaml.append("      ").append(item.endpoint()).append(": ").append(item.bearerEnabled()).append('\n');
        if (selected.stream().anyMatch(Item::effectiveBearer)) {
            yaml.append("    credentials:\n");
            for (Item item : selected) if (item.effectiveBearer()) yaml.append("      ").append(item.endpoint())
                    .append(": ${MALL_").append(item.endpoint().toUpperCase(Locale.ROOT).replace('-','_')).append("_TOKEN}\n");
        }
        return yaml.append("    webhook:\n      verification-keys: [\"${GROUPBUY_WEBHOOK_KEY}\"]\n").toString();
    }
}
