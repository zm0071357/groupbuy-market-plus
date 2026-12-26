package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.ShopAuthorizationConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.ShopAuthorizationConfigurationRepository.View;
import org.springframework.stereotype.Service;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 按商城开发者配置权限管理授权核验服务。 */
@Service
public class ShopAuthorizationConfigurationCase {
    private final DeveloperMallService malls;
    private final IDeveloperMallRepository developerMalls;
    private final ShopAuthorizationConfigurationRepository configurations;
    private final MallBearerPolicyCase bearerPolicy;

    public ShopAuthorizationConfigurationCase(DeveloperMallService malls, IDeveloperMallRepository developerMalls,
                                               ShopAuthorizationConfigurationRepository configurations,
                                               MallBearerPolicyCase bearerPolicy) {
        this.malls = malls;
        this.developerMalls = developerMalls;
        this.configurations = configurations;
        this.bearerPolicy = bearerPolicy;
    }

    /** 返回核验地址和凭证是否已配置。 */
    public View get(long actor, String mallId) {
        malls.requirePermission(mallId, actor, CONFIGURATION);
        return get(mallId);
    }

    boolean allowsAddress(String mallId, String url) {
        return configurations.allowsAddress(mallId, url);
    }

    View get(String mallId) {
        return configurations.findView(mallId).orElseGet(() -> new View(null, false, false));
    }

    /** 保存独立开关，地址变化时仅使用为新地址填写的凭证。 */
    public View save(long actor, String mallId, String verificationUrl, String credential, Boolean bearerEnabled) {
        return developerMalls.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, actor, CONFIGURATION);
            long revision = developerMalls.serviceConfigRevision(mallId);
            var saved = save(mallId, verificationUrl, credential, bearerEnabled);
            developerMalls.advanceServiceConfigRevision(mallId, revision);
            return saved;
        });
    }

    View save(String mallId, String verificationUrl, String credential, Boolean bearerEnabled) {
        View previous = configurations.findView(mallId).orElseGet(() -> new View(null, false, false));
        var update = MallEndpointBearerChange.resolve("店铺授权核验", verificationUrl, credential, bearerEnabled,
                previous.verificationUrl(), previous.bearerEnabled(), previous.credentialConfigured(),
                bearerPolicy.isGlobalEnabled(mallId));
        configurations.save(mallId, verificationUrl, credential, update.enabled(), update.retainCredential());
        return new View(verificationUrl, update.hasCredential(credential), update.enabled());
    }
}
