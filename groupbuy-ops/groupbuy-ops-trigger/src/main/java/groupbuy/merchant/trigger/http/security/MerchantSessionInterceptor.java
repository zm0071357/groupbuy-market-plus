package groupbuy.merchant.trigger.http.security;

import groupbuy.merchant.cases.account.IMerchantAuthCase;
import groupbuy.merchant.domain.account.model.valobj.MerchantIdentity;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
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
