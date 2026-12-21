package groupbuy.ops.domain.account.merchant.model.valobj;

/** Redis 中保存的邮箱验证码版本及带密钥摘要。 */
public record RegistrationCodeVO(String version, String digest) {
    @Override
    public String toString() {
        return "RegistrationCodeVO";
    }
}
