package groupbuy.merchant.trigger.http.security;

/** 提取商家接口请求头中的 Bearer 令牌。 */
public final class BearerAuthorization {

    private static final String PREFIX = "Bearer ";

    private BearerAuthorization() {
    }

    /** 未提供 Bearer 授权时返回空值。 */
    public static String token(String header) {
        if (header == null || !header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            return null;
        }
        return header.substring(PREFIX.length());
    }
}
