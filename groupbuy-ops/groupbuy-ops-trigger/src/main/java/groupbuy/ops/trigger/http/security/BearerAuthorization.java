package groupbuy.ops.trigger.http.security;

/** 从 HTTP 授权头提取令牌，将会话是否有效交给用例判断。 */
public final class BearerAuthorization {

    private static final String PREFIX = "Bearer ";

    private BearerAuthorization() {
    }

    /** 返回授权头中的 Bearer 令牌。 */
    public static String token(String header) {
        if (header == null || !header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            return null;
        }
        return header.substring(PREFIX.length());
    }
}
