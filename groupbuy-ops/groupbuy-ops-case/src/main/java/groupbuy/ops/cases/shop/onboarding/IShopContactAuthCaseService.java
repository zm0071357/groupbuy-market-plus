package groupbuy.ops.cases.shop.onboarding;

import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;

/** 商铺联系人的首次激活与已有邮箱确认授权。 */
public interface IShopContactAuthCaseService {

    /** 为首次通过验证码验证的新联系人签发设置密码凭证。 */
    String issueActivation(long accountId, String verifiedEmail);

    /** 已有外部账号通过邮箱验证时，为待确认授权签发短期证明。 */
    String issueConfirmationIfPending(long accountId, String verifiedEmail);

    /** 校验激活凭证并完成首次设置密码，数据库提交后签发普通会话。 */
    IMerchantAuthCaseService.AuthSession activate(String token, String password);
}
