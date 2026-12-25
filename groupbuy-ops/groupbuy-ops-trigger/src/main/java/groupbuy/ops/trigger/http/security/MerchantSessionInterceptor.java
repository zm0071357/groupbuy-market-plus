package groupbuy.ops.trigger.http.security;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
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
    private IMerchantAuthCaseService auth;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod) {
            String token = BearerAuthorization.token(request.getHeader(HttpHeaders.AUTHORIZATION));
            MerchantIdentityVO identity = auth.current(token);
            request.setAttribute(IDENTITY_ATTRIBUTE, identity);
        }
        return true;
    }

    /** 只读取已通过拦截器校验的商家账号编号，供日志关联。 */
    public static Long authenticatedActorId(HttpServletRequest request) {
        Object identity = request.getAttribute(IDENTITY_ATTRIBUTE);
        return identity instanceof MerchantIdentityVO merchant ? merchant.accountId() : null;
    }

    /** 读取已校验的商家会话身份。 */
    public static MerchantIdentityVO requireIdentity() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null
                && attributes.getAttribute(IDENTITY_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof MerchantIdentityVO identity) {
            return identity;
        }
        throw new MerchantException(MerchantErrorCodeEnum.UNAUTHENTICATED);
    }

}
