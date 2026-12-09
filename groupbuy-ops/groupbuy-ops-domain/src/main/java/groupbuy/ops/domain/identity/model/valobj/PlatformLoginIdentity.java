package groupbuy.ops.domain.identity.model.valobj;

/** 平台登录标识对应的账号归属，账号状态和权限由各自领域维护。 */
public record PlatformLoginIdentity(AccountType accountType, long accountId, String username, String verifiedEmail) {
    /** 账号编号所在的业务空间。 */
    public enum AccountType {
        OPERATOR, MERCHANT
    }
}
