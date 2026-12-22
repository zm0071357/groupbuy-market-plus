package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerProfileConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerProfileConfigurationRepository.View;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 由获授商城接入配置权限的开发者维护本商城的老带新用户资格查询服务。 */
@Service
@MerchantFeatureComponent
public class MallCustomerProfileConfigurationCase {
    private final DeveloperMallService malls;
    private final IDeveloperMallRepository developerMalls;
    private final MallCustomerProfileConfigurationRepository configurations;

    public MallCustomerProfileConfigurationCase(DeveloperMallService malls, IDeveloperMallRepository developerMalls,
                                               MallCustomerProfileConfigurationRepository configurations) {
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
    public View save(long actor, String mallId, String profileUrl, String credential) {
        return developerMalls.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, actor, CONFIGURATION);
            if (credential == null) {
                return configurations.findView(mallId)
                        .filter(view -> view.credentialConfigured() && view.profileUrl().equals(profileUrl))
                        .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER,
                                "首次配置或变更老带新用户资格查询服务地址时，请提供新的服务凭证"));
            }
            configurations.save(mallId, profileUrl, credential);
            return new View(profileUrl, true);
        });
    }
}
