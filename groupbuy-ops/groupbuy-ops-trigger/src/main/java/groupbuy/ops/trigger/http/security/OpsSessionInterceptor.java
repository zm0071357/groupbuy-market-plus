package groupbuy.ops.trigger.http.security;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.api.account.ops.OpsAuthApi;
import groupbuy.ops.cases.account.ops.IOpsSystemCaseService;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** 参数绑定前委托系统用例校验会话，入口后续读取同一个请求内的操作员身份。 */
@Component
public final class OpsSessionInterceptor implements HandlerInterceptor {
    private static final String IDENTITY_ATTRIBUTE = OpsSessionInterceptor.class.getName() + ".identity";

    @Resource
    private IOpsSystemCaseService system;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod) {
            String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
            String token = BearerAuthorization.token(authorization);
            OpsPlatformEnum platform = requestedPlatform(request.getHeader(OpsAuthApi.PLATFORM_HEADER));
            SessionIdentityVO identity = platform == OpsPlatformEnum.EXTERNAL
                    ? system.current(token) : system.current(token, platform);
            request.setAttribute(IDENTITY_ATTRIBUTE, identity);
        }
        return true;
    }

    /** 读取入口声明，旧请求默认从开放平台发起。 */
    public static OpsPlatformEnum requestedPlatform(String platform) {
        if (platform == null) {
            return OpsPlatformEnum.EXTERNAL;
        }
        try {
            return OpsPlatformEnum.valueOf(platform);
        } catch (IllegalArgumentException invalid) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    /** 只向开放平台会话开放外部入驻和审核。 */
    public static SessionIdentityVO requireExternalIdentity() {
        SessionIdentityVO identity = requireIdentity();
        if (identity.platform() != OpsPlatformEnum.EXTERNAL) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
        return identity;
    }

    /** 返回已认证的操作员 ID，供日志关联，未认证时为空。 */
    public static Long authenticatedActorId(HttpServletRequest request) {
        return request.getAttribute(IDENTITY_ATTRIBUTE) instanceof SessionIdentityVO identity ? identity.id() : null;
    }

    /** 读取本次请求在参数绑定前校验通过的操作员身份。 */
    public static SessionIdentityVO requireIdentity() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null
                && attributes.getAttribute(IDENTITY_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof SessionIdentityVO identity) {
            return identity;
        }
        throw new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED);
    }
}
