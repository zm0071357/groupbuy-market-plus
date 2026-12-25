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
import java.util.regex.Pattern;

/** 验证核心服务的独立凭证，再信任核心传来的商城编号。 */
@Component
public class ShopIntakeServiceInterceptor implements HandlerInterceptor {
    private static final String MALL_ATTRIBUTE = ShopIntakeServiceInterceptor.class.getName() + ".mallId";
    private static final String MALL_HEADER = "X-Mall-Id";
    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");

    private final byte[] expected;

    /** 仅在配置有效的独立服务凭证后接受内网上报。 */
    public ShopIntakeServiceInterceptor(
            @Value("${groupbuy.ops.shop-intake-service-token:${GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN:}}") String token) {
        expected = token.length() >= 32 && token.chars().allMatch(ch -> ch >= 33 && ch <= 126)
                ? ("Bearer " + token).getBytes(StandardCharsets.UTF_8) : new byte[0];
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        String authorization = singleHeader(request, HttpHeaders.AUTHORIZATION);
        if (expected.length == 0 || authorization == null
                || !MessageDigest.isEqual(expected, authorization.getBytes(StandardCharsets.UTF_8))) {
            throw new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED);
        }
        String mallId = singleHeader(request, MALL_HEADER);
        if (mallId == null || !MALL_ID.matcher(mallId).matches()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "缺少有效的商城标识");
        }
        request.setAttribute(MALL_ATTRIBUTE, mallId);
        return true;
    }

    /** 从已认证的核心服务请求读取可信商城归属。 */
    public static String requireMallId() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null && attributes.getAttribute(MALL_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof String mallId) {
            return mallId;
        }
        throw new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED);
    }

    private static String singleHeader(HttpServletRequest request, String name) {
        var values = request.getHeaders(name);
        if (values == null || !values.hasMoreElements()) {
            return null;
        }
        String value = values.nextElement();
        return values.hasMoreElements() ? null : value;
    }
}
