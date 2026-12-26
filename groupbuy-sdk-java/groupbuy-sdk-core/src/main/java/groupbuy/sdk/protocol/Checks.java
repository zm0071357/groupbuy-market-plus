package groupbuy.sdk.protocol;

import java.net.URI;

/** 只校验协议边界，不归一化用户、店铺或订单号。 */
public final class Checks {
    private Checks() {}

    /** 拒绝无效字段，错误提示仅包含字段名。 */
    public static void require(boolean valid, String field) {
        if (!valid) throw new IllegalArgumentException("请检查 " + field);
    }

    /** 商城内的业务标识。 */
    public static String id(String value, int limit, String field) {
        require(value != null && !value.isEmpty() && value.codePointCount(0, value.length()) <= limit
                && !Character.isWhitespace(value.codePointAt(0))
                && !Character.isWhitespace(value.codePointBefore(value.length()))
                && value.codePoints().noneMatch(c -> Character.isISOControl(c) || c >= 0xd800 && c <= 0xdfff), field);
        return value;
    }

    /** 校验商城编号。 */
    public static String mall(String id) {
        require(id != null && id.matches("[a-z0-9][a-z0-9_-]{0,31}"), "mallId");
        return id;
    }

    /** 商城订单号使用 ASCII 且区分大小写。 */
    public static String order(String id) {
        require(id != null && id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}"), "outTradeNo");
        return id;
    }

    /** 标准服务地址拒绝歧义路径，不允许重定向到其他主机。 */
    public static String https(String url, int limit, boolean base) {
        URI u;
        try { u = URI.create(url); }
        catch (RuntimeException e) { throw new IllegalArgumentException("请检查 HTTPS 地址"); }
        require(url.length() <= limit && "https".equals(u.getScheme()) && u.getHost() != null
                && u.getRawUserInfo() == null && u.getRawQuery() == null && u.getRawFragment() == null
                && u.getPort() != 0 && u.getPort() <= 65535, "HTTPS 地址");
        if (base) {
            require(u.getRawPath().matches("(?:/[A-Za-z0-9._-]+)*/?") && u.normalize().equals(u), "基础路径");
            return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        }
        require(!u.getPath().replaceAll("/+$", "").endsWith("/trade/test-notify"), "正式通知不得使用联调专用地址");
        return url;
    }
}
