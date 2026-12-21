package groupbuy.ops.domain.shop.onboarding.adapter.port;

import java.util.Optional;

/** 签发和解析由邮箱验证码换得的短期、用途受限的凭证。 */
public interface IShopContactProofPort {

    /** 签发仅适用于指定用途的凭证。 */
    String issue(Purpose purpose, long accountId, String verifiedEmail);

    /** 获取对应凭证的邮箱和账号归属。缺失或过期时返回空。 */
    Optional<Proof> find(Purpose purpose, String token);

    /** 两种凭证分别用于首次设置密码和确认已有账号的新商铺授权。 */
    enum Purpose {
        ACTIVATION, GRANT_CONFIRMATION
    }

    /** 确认过邮箱归属的账号标识。 */
    record Proof(long accountId, String email) {
        @Override
        public String toString() {
            return "ShopContactProof[accountId=" + accountId + "]";
        }
    }
}
