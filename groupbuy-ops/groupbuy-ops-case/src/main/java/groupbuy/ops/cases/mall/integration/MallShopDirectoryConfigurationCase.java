package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallShopDirectoryConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallShopDirectoryConfigurationRepository.View;
import org.springframework.stereotype.Service;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 由获授商城接入配置权限的开发者维护本商城的店铺资料服务。 */
@Service
public class MallShopDirectoryConfigurationCase {
    private final DeveloperMallService malls;
    private final IDeveloperMallRepository developerMalls;
    private final MallShopDirectoryConfigurationRepository configurations;
    private final MallBearerPolicyCase bearerPolicy;

    public MallShopDirectoryConfigurationCase(DeveloperMallService malls, IDeveloperMallRepository developerMalls,
                                               MallShopDirectoryConfigurationRepository configurations,
                                               MallBearerPolicyCase bearerPolicy) {
        this.malls = malls;
        this.developerMalls = developerMalls;
        this.configurations = configurations;
        this.bearerPolicy = bearerPolicy;
    }

    /** 按当前开发者权限读取商城配置。 */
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
    public View save(long actor, String mallId, String directoryUrl, String credential, Boolean bearerEnabled) {
        return developerMalls.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, actor, CONFIGURATION);
            long revision = developerMalls.serviceConfigRevision(mallId);
            var saved = save(mallId, directoryUrl, credential, bearerEnabled);
            developerMalls.advanceServiceConfigRevision(mallId, revision);
            return saved;
        });
    }

    View save(String mallId, String directoryUrl, String credential, Boolean bearerEnabled) {
        View previous = configurations.findView(mallId).orElseGet(() -> new View(null, false, false));
        var update = MallEndpointBearerChange.resolve("店铺资料服务", directoryUrl, credential, bearerEnabled,
                previous.directoryUrl(), previous.bearerEnabled(), previous.credentialConfigured(),
                bearerPolicy.isGlobalEnabled(mallId));
        configurations.save(mallId, directoryUrl, credential, update.enabled(), update.retainCredential());
        return new View(directoryUrl, update.hasCredential(credential), update.enabled());
    }
}
