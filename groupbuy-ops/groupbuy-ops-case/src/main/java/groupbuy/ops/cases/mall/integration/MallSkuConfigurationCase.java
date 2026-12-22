package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository.View;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 获得商城接入配置权限的开发者管理本商城商品服务。 */
@MerchantFeatureComponent
@Service
public class MallSkuConfigurationCase {
    private final DeveloperMallService malls;
    private final IDeveloperMallRepository developerMalls;
    private final MallSkuConfigurationRepository configurations;

    public MallSkuConfigurationCase(DeveloperMallService malls, IDeveloperMallRepository developerMalls,
                                    MallSkuConfigurationRepository configurations) {
        this.malls = malls;
        this.developerMalls = developerMalls;
        this.configurations = configurations;
    }

    /** 查询当前商城的地址及凭证状态。 */
    public View get(long actor, String mallId) {
        malls.requirePermission(mallId, actor, CONFIGURATION);
        return configurations.findView(mallId).orElseGet(() -> new View(null, null, false));
    }

    /** 验证配置授权，并在任一地址变化时要求提供凭证。 */
    public View save(long actor, String mallId, String searchUrl, String verifyUrl, String credential) {
        return developerMalls.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, actor, CONFIGURATION);
            if (credential == null) {
                return configurations.findView(mallId)
                        .filter(view -> view.credentialConfigured() && view.searchUrl().equals(searchUrl)
                                && view.verifyUrl().equals(verifyUrl))
                        .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER,
                                "首次配置或变更商品服务地址时，请提供新的服务凭证"));
            }
            configurations.save(mallId, searchUrl, verifyUrl, credential);
            return new View(searchUrl, verifyUrl, true);
        });
    }
}
