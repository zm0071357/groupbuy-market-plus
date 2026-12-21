package groupbuy.ops.domain.mall.onboarding.adapter.port;

/** 以稳定登记标识在拼团核心登记并启用商城。 */
public interface ICoreMallRegistrationPort {
    /** 商城编号为空时由核心分配，已有编号时按原编号登记。重放返回已登记的编号，凭证为空。 */
    MallRegistrationCredentialVO register(String registrationId, String mallId, String name, String callbackUrl);

    /** 仅向本次开通调用者返回的凭证，不写入运营库。 */
    record MallRegistrationCredentialVO(String mallId, String token) {
    }
}
