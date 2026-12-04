package groupbuy.market.plus.api.dto;

/** 中台运营后台使用的商城接入协议。 */
public final class MallAccessDTO {

    private MallAccessDTO() {
    }

    /** 登记申请。mallId 由运营指定，在中台内唯一。 */
    public record Register(String mallId, String name, String callbackUrl) {
    }

    /** 配置更新。enabled 为空时拒绝请求。 */
    public record Update(String name, Boolean enabled, String callbackUrl) {
    }

    /** 查询返回的登记信息。 */
    public record Mall(String mallId, String name, boolean enabled, String callbackUrl) {
    }

    /** 登记或轮换成功时返回的凭证。明文只能从当前响应取得。 */
    public record Credential(String mallId, String token) {

        @Override
        public String toString() {
            return "Credential[mallId=" + mallId + "]";
        }
    }
}
