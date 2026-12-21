package groupbuy.ops.trigger.http.security;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

import java.util.regex.Pattern;

/** 从店铺工作区 HTTP 请求读取一张单店 Bearer 凭证。 */
public final class ShopWorkspaceTokens {
    private static final Pattern AUTHORIZATION = Pattern.compile("(?i:Bearer) ([A-Za-z0-9_-]{43})");

    private ShopWorkspaceTokens() {
    }

    /** 缺失、重复或错误格式的请求头按会话无效处理。 */
    public static String require(HttpServletRequest request) {
        var values = request.getHeaders(HttpHeaders.AUTHORIZATION);
        if (values == null || !values.hasMoreElements()) {
            throw ShopSsoException.sessionInvalid();
        }
        var token = AUTHORIZATION.matcher(values.nextElement());
        if (values.hasMoreElements() || !token.matches()) {
            throw ShopSsoException.sessionInvalid();
        }
        return token.group(1);
    }
}
