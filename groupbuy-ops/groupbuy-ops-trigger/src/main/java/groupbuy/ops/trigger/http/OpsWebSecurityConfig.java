package groupbuy.ops.trigger.http;

import cn.dev33.satoken.interceptor.SaInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 在接口授权前验证内部操作员会话。 */
@Configuration
public class OpsWebSecurityConfig implements WebMvcConfigurer {

    static final String API_BASE = "/ops/api/v1";

    private final OpsAuthorization authorization;

    public OpsWebSecurityConfig(OpsAuthorization authorization) {
        this.authorization = authorization;
    }

    /** 登录入口公开，其余运营入口先校验会话，再检查接口声明的权限。 */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                request.setAttribute(OpsAuthorization.REQUEST_IDENTITY, authorization.verifySession());
                return true;
            }
        }).addPathPatterns(API_BASE + "/**").excludePathPatterns(API_BASE + "/auth/login");
        registry.addInterceptor(new SaInterceptor()).addPathPatterns(API_BASE + "/**");
    }
}
