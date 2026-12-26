package groupbuy.sdk.server.protocol;

import lombok.Getter;
import java.util.Arrays;

/** v1 标准路径。自定义映射不改变请求方式和响应协议。 */
@Getter
public enum Endpoint {
    AUTH("shop-auth", "/shop/authorize", 16),
    PROFILE("shop-profile", "/shop/profile", 128),
    SEARCH("sku-search", "/sku/search", 512),
    VERIFY("sku-verify", "/sku/verify", 512),
    CUSTOMER("customer-eligibility", "/customer/eligibility", 512),
    SIMULATION("trade-test", "/trade/test-notify", 0),
    NOTIFY("trade-notify", "/trade/notify", 0);

    private final String key, path;
    private final int responseLimit;
    Endpoint(String key, String path, int kib) {
        this.key = key;
        this.path = path;
        this.responseLimit = kib * 1024;
    }
    public String method() { return this == CUSTOMER ? "GET" : "POST"; }
    public int requestLimit() { return this == NOTIFY ? 1048576 : 262144; }
    public static Endpoint named(String value) {
        return Arrays.stream(values()).filter(e -> e.key.equals(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知的 SDK 端点"));
    }
}
