package groupbuy.market.plus.domain.mall.model.valobj;

/** 已鉴权商城发起单店登录的请求与授权结果。 */
public final class ShopSsoLaunchVO {
    private ShopSsoLaunchVO() {}

    public record Request(String externalShopId, String operatorId, String mallSessionId) {}

    public record Launch(String launchUrl, int expiresInSeconds) {
        @Override
        public String toString() {
            return "Launch[expiresInSeconds=" + expiresInSeconds + "]";
        }
    }

    public record Result(int status, String code, String info, Launch launch) {}
}
