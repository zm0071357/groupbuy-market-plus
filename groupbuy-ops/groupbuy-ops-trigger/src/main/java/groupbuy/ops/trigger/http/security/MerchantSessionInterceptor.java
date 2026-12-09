package groupbuy.ops.trigger.http.security;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.cases.account.IMerchantAuthCase;
import groupbuy.ops.domain.account.model.valobj.MerchantIdentity;
import groupbuy.ops.types.MerchantError;
import groupbuy.ops.types.MerchantException;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** 在参数绑定前确认商家会话，供同一请求内的接口复用账号身份。 */
@MerchantFeatureComponent
@Component
public final class MerchantSessionInterceptor implements HandlerInterceptor {

    private static final String IDENTITY_ATTRIBUTE = MerchantSessionInterceptor.class.getName() + ".identity";

    @Resource
    private IMerchantAuthCase auth;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod) {
            String token = BearerAuthorization.token(request.getHeader(HttpHeaders.AUTHORIZATION));
            MerchantIdentity identity = auth.current(token);
            request.setAttribute(IDENTITY_ATTRIBUTE, identity);
        }
        return true;
    }

    /** 读取已校验的商家会话身份。 */
    public static MerchantIdentity requireIdentity() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null
                && attributes.getAttribute(IDENTITY_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof MerchantIdentity identity) {
            return identity;
        }
        throw new MerchantException(MerchantError.UNAUTHENTICATED);
    }

}
