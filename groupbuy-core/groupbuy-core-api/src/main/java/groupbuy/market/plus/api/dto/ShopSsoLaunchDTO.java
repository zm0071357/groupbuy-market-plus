package groupbuy.market.plus.api.dto;

/** 商城发起一次工作区登录所使用的协议字段。 */
public final class ShopSsoLaunchDTO {
    private ShopSsoLaunchDTO() {}

    /** scope 为空时沿用原有单店请求。 */
    public record Request(String externalShopId, String operatorId, String mallSessionId, String scope) {
        public Request(String externalShopId, String operatorId, String mallSessionId) {
            this(externalShopId, operatorId, mallSessionId, null);
        }
    }

    public record Launch(String launchUrl, int expiresInSeconds) {
        @Override
        public String toString() {
            return "Launch[expiresInSeconds=" + expiresInSeconds + "]";
        }
    }
}
