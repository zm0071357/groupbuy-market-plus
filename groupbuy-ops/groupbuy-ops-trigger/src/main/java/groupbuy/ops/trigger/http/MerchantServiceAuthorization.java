package groupbuy.ops.trigger.http;

import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** 验证商家后端的服务身份，再接收其已授权的商城与店铺范围。 */
@Configuration
public class MerchantServiceAuthorization implements WebMvcConfigurer {
    public static final String BASE = "/internal/merchant/v1";
    public static final String REQUEST_ACTOR = "groupbuy.merchant.actor";

    private final byte[] expected;

    public MerchantServiceAuthorization(@Value("${groupbuy.ops.merchant-service-token:}") String token) {
        this.expected = token.length() >= 32 && token.chars().allMatch(ch -> ch >= 33 && ch <= 126)
                ? ("Bearer " + token).getBytes(StandardCharsets.UTF_8) : new byte[0];
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                String authorization = request.getHeader("Authorization");
                if (expected.length == 0 || authorization == null
                        || !MessageDigest.isEqual(expected, authorization.getBytes(StandardCharsets.UTF_8))) {
                    throw new OpsException(OpsError.UNAUTHENTICATED);
                }
                request.setAttribute(REQUEST_ACTOR, new Actor(
                        identifier(request.getHeader("X-Merchant-Actor-Id"), true),
                        identifier(request.getHeader("X-Merchant-Mall-Id"), false),
                        identifier(request.getHeader("X-Merchant-Shop-Id"), false)));
                return true;
            }
        }).addPathPatterns(BASE, BASE + "/**");
    }

    private String identifier(String value, boolean required) {
        if (value == null && !required) return null;
        if (value == null || value.isBlank() || value.length() > 64 || !value.equals(value.strip())
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new OpsException(OpsError.INVALID_PARAMETER);
        }
        return value;
    }

    /** 商家后端鉴权后传来的申请人或店铺授权上下文。 */
    public record Actor(String actorId, String mallId, String merchantId) {}
}
