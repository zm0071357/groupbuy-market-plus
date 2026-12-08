package groupbuy.ops.config;

import groupbuy.ops.api.system.OpsAuthApi;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 装配运营 HTTP 入口的请求会话校验。 */
@Configuration(proxyBeanMethods = false)
public class OpsWebConfiguration implements WebMvcConfigurer {
    @Resource
    private OpsSessionInterceptor sessionInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessionInterceptor)
                .addPathPatterns(OpsAuthApi.API_BASE + "/system/**",
                        OpsAuthApi.API_BASE + "/auth/me", OpsAuthApi.API_BASE + "/auth/logout");
    }
}
