package groupbuy.market.plus.domain.mall.model.valobj;

/** 已鉴权商城发起工作区登录的请求与授权结果。 */
public final class ShopSsoLaunchVO {
    private ShopSsoLaunchVO() {}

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

    public record Result(int status, String code, String info, Launch launch) {}
}
