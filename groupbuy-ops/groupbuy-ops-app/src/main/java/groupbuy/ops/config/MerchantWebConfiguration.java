package groupbuy.ops.config;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.api.mall.onboarding.MerchantOnboardingApi;
import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.shop.onboarding.ShopMembershipApi;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 注册商家平台会话适用的接口范围。 */
@MerchantFeatureComponent
@Configuration
public class MerchantWebConfiguration implements WebMvcConfigurer {

    @Resource
    private MerchantSessionInterceptor sessionInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessionInterceptor)
                .addPathPatterns("/merchant/api/v1/auth/me", "/merchant/api/v1/auth/logout",
                        MerchantOnboardingApi.BASE, MerchantOnboardingApi.ONBOARDING_BASE + "/**",
                        ShopMembershipApi.BASE, ShopMembershipApi.BASE + "/**",
                        DeveloperMallApi.BASE, DeveloperMallApi.BASE + "/**",
                        "/merchant/api/v1/campaign-access", "/merchant/api/v1/malls/*/campaigns",
                        "/merchant/api/v1/malls/*/campaigns/**", "/merchant/api/v1/malls/*/campaign-grants",
                        "/merchant/api/v1/shops/*/campaigns", "/merchant/api/v1/shops/*/campaigns/**",
                        "/merchant/api/v1/shops/*/campaign-products");
    }
}
