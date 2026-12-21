package groupbuy.market.plus.api.dto;

/** 商城发起一次单店登录所使用的协议字段。 */
public final class ShopSsoLaunchDTO {
    private ShopSsoLaunchDTO() {}

    public record Request(String externalShopId, String operatorId, String mallSessionId) {}

    public record Launch(String launchUrl, int expiresInSeconds) {
        @Override
        public String toString() {
            return "Launch[expiresInSeconds=" + expiresInSeconds + "]";
        }
    }
}
