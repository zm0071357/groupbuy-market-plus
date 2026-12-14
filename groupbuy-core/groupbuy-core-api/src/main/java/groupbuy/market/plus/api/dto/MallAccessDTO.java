package groupbuy.market.plus.api.dto;

/** 中台运营后台使用的商城接入协议。 */
public final class MallAccessDTO {

    private MallAccessDTO() {
    }

    /** 登记申请。mallId 由运营指定，在中台内唯一。 */
    public record Register(String mallId, String name) {
    }

    /** 入驻开通时保存用于入驻联调的地址。 */
    public record RegisterOnboarding(String mallId, String name, String callbackUrl) {
    }

    /** 配置更新。enabled 为空时拒绝请求。 */
    public record Update(String name, Boolean enabled) {
    }

    /** 变更已接入商城的名称。 */
    public record UpdateProfileRequestDTO(String name) {
    }

    /** 变更接入启停状态，enabled 必填。 */
    public record UpdateEnabledRequestDTO(Boolean enabled) {
    }

    /** 已接入商城列表使用的基本资料。 */
    public record MallSummary(String mallId, String name, boolean enabled) {
    }

    /** 入驻与商铺入驻联调查询使用的登记资料。 */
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
