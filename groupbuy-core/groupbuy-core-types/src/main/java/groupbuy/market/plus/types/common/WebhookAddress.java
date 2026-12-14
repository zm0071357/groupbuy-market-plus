package groupbuy.market.plus.types.common;

import java.net.URI;

/** 校验商城通过接口提交的 HTTPS 回调地址格式。 */
public final class WebhookAddress {

    private static final int MAX_LENGTH = 2048;

    private WebhookAddress() {
    }

    /** 判断地址能否作为现有商城回调网关的目标。 */
    public static boolean isValid(String address) {
        if (address == null || address.length() > MAX_LENGTH) {
            return false;
        }
        try {
            URI uri = URI.create(address);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getPort() != 0 && uri.getPort() <= 65535 && uri.getRawUserInfo() == null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
