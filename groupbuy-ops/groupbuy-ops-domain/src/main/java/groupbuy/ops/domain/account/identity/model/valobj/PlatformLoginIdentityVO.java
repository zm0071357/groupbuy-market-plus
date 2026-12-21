package groupbuy.ops.domain.account.identity.model.valobj;

/** 平台登录标识对应的账号归属，账号状态和权限由各自领域维护。 */
public record PlatformLoginIdentityVO(AccountTypeEnum accountType, long accountId, String username, String verifiedEmail) {
    /** 账号编号所在的业务空间。 */
    public enum AccountTypeEnum {
        OPERATOR, MERCHANT
    }
}
