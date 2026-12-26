package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallBearerPolicyRepository;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.springframework.stereotype.Service;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 在商城接入权限范围内管理全局 Bearer 开关。 */
@Service
public class MallBearerPolicyCase {
    private final DeveloperMallService malls;
    private final IDeveloperMallRepository developerMalls;
    private final MallBearerPolicyRepository policies;

    public MallBearerPolicyCase(DeveloperMallService malls, IDeveloperMallRepository developerMalls,
                                MallBearerPolicyRepository policies) {
        this.malls = malls;
        this.developerMalls = developerMalls;
        this.policies = policies;
    }

    /** 查询当前开发者有接入配置权限的商城。 */
    public boolean get(long actor, String mallId) {
        malls.requirePermission(mallId, actor, CONFIGURATION);
        return isGlobalEnabled(mallId);
    }

    /** 供已经校验过商城配置权限的单项保存用例读取开关。 */
    public boolean isGlobalEnabled(String mallId) {
        return policies.isGlobalEnabled(mallId);
    }

    /** 启用前校验所有已登记接口，与单项配置共用商城行锁。 */
    public boolean save(long actor, String mallId, boolean enabled) {
        return developerMalls.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, actor, CONFIGURATION);
            long revision = developerMalls.serviceConfigRevision(mallId);
            var saved = save(mallId, enabled);
            developerMalls.advanceServiceConfigRevision(mallId, revision);
            return saved;
        });
    }

    boolean save(String mallId, boolean enabled) {
        if (enabled) {
            var missing = policies.findConfiguredEndpointsWithoutCredential(mallId);
            if (!missing.isEmpty()) {
                throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER,
                        "请先为以下接口配置服务凭证：" + String.join("、", missing));
            }
        }
        policies.saveGlobalEnabled(mallId, enabled);
        return enabled;
    }
}
