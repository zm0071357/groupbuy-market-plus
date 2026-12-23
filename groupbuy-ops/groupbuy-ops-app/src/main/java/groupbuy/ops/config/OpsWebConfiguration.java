package groupbuy.ops.config;

import groupbuy.ops.api.activity.enforcement.ActivityEnforcementApi;
import groupbuy.ops.api.account.ops.configuration.OpsDccParameterApi;
import groupbuy.ops.api.account.identity.OperatorEmailApi;
import groupbuy.ops.api.mall.catalog.InternalActivitySkuApi;
import groupbuy.ops.api.mall.catalog.InternalMallAudienceTagApi;
import groupbuy.ops.api.mall.developer.OpsDeveloperMallRecoveryApi;
import groupbuy.ops.api.mall.onboarding.MerchantMallApplicationApi;
import groupbuy.ops.api.mall.onboarding.OpsMallApplicationApi;
import groupbuy.ops.api.mall.management.OpsMallManagementApi;
import groupbuy.ops.api.shop.onboarding.MallShopApplicationApi;
import groupbuy.ops.api.shop.onboarding.OpsShopApplicationApi;
import groupbuy.ops.api.shop.access.ShopSsoApi;
import groupbuy.ops.api.account.ops.OpsAuthApi;
import groupbuy.ops.trigger.http.security.MerchantServiceInterceptor;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import groupbuy.ops.trigger.http.security.ShopIntakeServiceInterceptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 装配运营 HTTP 入口的请求会话校验。 */
@Configuration(proxyBeanMethods = false)
public class OpsWebConfiguration implements WebMvcConfigurer {
    @Resource
    private OpsSessionInterceptor sessionInterceptor;

    @Resource
    private MerchantServiceInterceptor merchantServiceInterceptor;

    @Resource
    private ShopIntakeServiceInterceptor shopIntakeServiceInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessionInterceptor)
                .addPathPatterns(OpsAuthApi.API_BASE + "/system/**",
                        OpsAuthApi.API_BASE + "/auth/me", OpsAuthApi.API_BASE + "/auth/logout", OperatorEmailApi.BASE + "/**",
                        OpsMallApplicationApi.BASE, OpsMallApplicationApi.BASE + "/**",
                        OpsMallManagementApi.BASE, OpsMallManagementApi.BASE + "/**",
                        ActivityEnforcementApi.BASE, ActivityEnforcementApi.BASE + "/**",
                        OpsDccParameterApi.BASE, OpsDccParameterApi.BASE + "/**",
                        OpsShopApplicationApi.BASE, OpsShopApplicationApi.BASE + "/**",
                        OpsDeveloperMallRecoveryApi.BASE, OpsDeveloperMallRecoveryApi.BASE + "/**");
        registry.addInterceptor(merchantServiceInterceptor)
                .addPathPatterns(MerchantMallApplicationApi.BASE, MerchantMallApplicationApi.BASE + "/**");
        registry.addInterceptor(shopIntakeServiceInterceptor)
                .addPathPatterns(MallShopApplicationApi.BASE, MallShopApplicationApi.BASE + "/**",
                        ShopSsoApi.INTERNAL_LAUNCH, InternalMallAudienceTagApi.BASE, InternalActivitySkuApi.BASE);
    }
}
