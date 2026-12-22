package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.ShopAuthorizationConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.ShopAuthorizationConfigurationRepository.View;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 按商城开发者配置权限管理授权核验服务。 */
@MerchantFeatureComponent
@Service
public class ShopAuthorizationConfigurationCase {
    private final DeveloperMallService malls;
    private final IDeveloperMallRepository developerMalls;
    private final ShopAuthorizationConfigurationRepository configurations;

    public ShopAuthorizationConfigurationCase(DeveloperMallService malls, IDeveloperMallRepository developerMalls,
                                               ShopAuthorizationConfigurationRepository configurations) {
        this.malls = malls;
        this.developerMalls = developerMalls;
        this.configurations = configurations;
    }

    /** 返回核验地址和凭证是否已配置。 */
    public View get(long actor, String mallId) {
        malls.requirePermission(mallId, actor, CONFIGURATION);
        return configurations.findView(mallId).orElseGet(() -> new View(null, false));
    }

    /** 地址变更时必须同时更换服务凭证，避免将原凭证发往新地址。 */
    public View save(long actor, String mallId, String verificationUrl, String credential) {
        return developerMalls.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, actor, CONFIGURATION);
            if (credential == null) {
                return configurations.findView(mallId)
                        .filter(view -> view.credentialConfigured() && view.verificationUrl().equals(verificationUrl))
                        .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER,
                                "首次配置或更换核验地址时，请提供新的核验凭证"));
            }
            configurations.save(mallId, verificationUrl, credential);
            return new View(verificationUrl, true);
        });
    }
}
