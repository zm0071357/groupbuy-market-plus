package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallShopDirectoryConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallShopDirectoryConfigurationRepository.View;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 由获授商城接入配置权限的开发者维护本商城的店铺资料服务。 */
@Service
@MerchantFeatureComponent
public class MallShopDirectoryConfigurationCase {
    private final DeveloperMallService malls;
    private final IDeveloperMallRepository developerMalls;
    private final MallShopDirectoryConfigurationRepository configurations;

    public MallShopDirectoryConfigurationCase(DeveloperMallService malls, IDeveloperMallRepository developerMalls,
                                               MallShopDirectoryConfigurationRepository configurations) {
        this.malls = malls;
        this.developerMalls = developerMalls;
        this.configurations = configurations;
    }

    /** 按当前开发者权限读取商城配置。 */
    public View get(long actor, String mallId) {
        malls.requirePermission(mallId, actor, CONFIGURATION);
        return configurations.findView(mallId).orElseGet(() -> new View(null, false));
    }

    /** 配置变更要求提供对应新地址的凭证。 */
    public View save(long actor, String mallId, String directoryUrl, String credential) {
        return developerMalls.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, actor, CONFIGURATION);
            if (credential == null) {
                return configurations.findView(mallId)
                        .filter(view -> view.credentialConfigured() && view.directoryUrl().equals(directoryUrl))
                        .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER,
                                "首次配置或变更店铺资料服务地址时，请提供新的服务凭证"));
            }
            configurations.save(mallId, directoryUrl, credential);
            return new View(directoryUrl, true);
        });
    }
}
