package groupbuy.ops.trigger.http.security;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** 在内网入口绑定请求前验证商家服务身份，再接收其传来的可信申请人标识。 */
@Component
public class MerchantServiceInterceptor implements HandlerInterceptor {
    private static final String ACTOR_ATTRIBUTE = MerchantServiceInterceptor.class.getName() + ".applicant";
    private static final String ACTOR_HEADER = "X-Merchant-Actor-Id";

    private final byte[] expected;

    /** 没有配置独立服务凭证时关闭内网投递入口。 */
    public MerchantServiceInterceptor(@Value("${groupbuy.ops.merchant-service-token:}") String token) {
        expected = token.length() >= 32 && token.chars().allMatch(ch -> ch >= 33 && ch <= 126)
                ? ("Bearer " + token).getBytes(StandardCharsets.UTF_8) : new byte[0];
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (expected.length == 0 || authorization == null
                || !MessageDigest.isEqual(expected, authorization.getBytes(StandardCharsets.UTF_8))) {
            throw new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED);
        }
        String applicant = request.getHeader(ACTOR_HEADER);
        if (applicant == null || applicant.isBlank() || applicant.length() > 64 || !applicant.equals(applicant.strip())
                || applicant.codePoints().anyMatch(Character::isISOControl)) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        request.setAttribute(ACTOR_ATTRIBUTE, applicant);
        return true;
    }

    /** 从当前请求读取已认证商家服务提供的申请人身份。 */
    public static String requireApplicant() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null && attributes.getAttribute(ACTOR_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof String applicant) {
            return applicant;
        }
        throw new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED);
    }
}
