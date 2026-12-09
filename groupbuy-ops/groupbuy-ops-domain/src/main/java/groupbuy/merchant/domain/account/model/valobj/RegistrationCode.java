package groupbuy.merchant.domain.account.model.valobj;

/** Redis 中保存的邮箱验证码版本及带密钥摘要。 */
public record RegistrationCode(String version, String digest) {
    @Override
    public String toString() {
        return "RegistrationCode";
    }
}
