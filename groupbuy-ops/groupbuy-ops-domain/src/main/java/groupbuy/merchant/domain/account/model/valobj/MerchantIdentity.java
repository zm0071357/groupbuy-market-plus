package groupbuy.merchant.domain.account.model.valobj;

/** 从商家会话与当前账号读取的身份，供用例校验申请归属。 */
public record MerchantIdentity(long accountId, String email, AccountRole role, String username) {
    public MerchantIdentity(long accountId, String email, AccountRole role) {
        this(accountId, email, role, null);
    }
}
