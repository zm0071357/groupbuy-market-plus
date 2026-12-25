package groupbuy.ops.domain.account.merchant.model.valobj;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;

/** 从商家会话与当前账号读取的身份，供用例校验申请归属。 */
public record MerchantIdentityVO(long accountId, String email, AccountRoleEnum role, String username) {
    public MerchantIdentityVO(long accountId, String email, AccountRoleEnum role) {
        this(accountId, email, role, null);
    }

    /** 返回有权发起入驻申请的账号编号。 */
    public long requireMallApplicantId() {
        if (!role.canApplyForMallOnboarding()) {
            throw new MerchantException(MerchantErrorCodeEnum.FORBIDDEN);
        }
        return accountId;
    }
}
