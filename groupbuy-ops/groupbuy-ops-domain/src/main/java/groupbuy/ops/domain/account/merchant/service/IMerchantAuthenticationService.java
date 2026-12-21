package groupbuy.ops.domain.account.merchant.service;

import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;

/** 商家账号认证与通知资格，统一检查凭据和当前账号状态。 */
public interface IMerchantAuthenticationService {

    /** 兼容使用原邮箱登录的商家账号。 */
    MerchantIdentityVO authenticateByEmail(String emailInput, String password);

    /** 校验统一登录入口已定位账号的密码。 */
    MerchantIdentityVO authenticateByAccountId(long accountId, String password);

    /** 验证已通过邮箱认证的账号仍然启用。 */
    MerchantIdentityVO authenticateVerifiedEmail(long accountId);

    /** 校验会话所关联的账号仍然启用。 */
    MerchantIdentityVO requireActiveSessionAccount(long accountId);

    /** 校验密码并返回符合注册成功通知重发条件的账号。 */
    MerchantIdentityVO requireRegistrationNoticeRecipient(String emailInput, String password);
}
