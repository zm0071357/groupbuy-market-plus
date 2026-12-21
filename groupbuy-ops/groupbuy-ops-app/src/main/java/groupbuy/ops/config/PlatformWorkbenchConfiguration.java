package groupbuy.ops.config;

import groupbuy.ops.trigger.http.PlatformWorkbenchController;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 使用既有运营会话保护入驻工作台。 */
@Configuration(proxyBeanMethods = false)
public class PlatformWorkbenchConfiguration implements WebMvcConfigurer {
    private final OpsSessionInterceptor interceptor;

    public PlatformWorkbenchConfiguration(OpsSessionInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor)
                .addPathPatterns(PlatformWorkbenchController.BASE, PlatformWorkbenchController.BASE + "/**");
    }
}
