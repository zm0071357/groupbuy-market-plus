package groupbuy.ops.cases.account.merchant;

import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;

/** 商城开发者注册、认证及会话管理的用例。 */
public interface IMerchantAuthCaseService {
    /** 受理邮箱注册验证码请求。 */
    int sendRegistrationCode(String email, String clientIp);

    /** 校验验证码，创建账号并签发会话。 */
    AuthSession register(String email, String verificationCode, String password);

    /** 使用旧版邮箱密码协议签发会话。 */
    AuthSession login(String email, String password);

    /** 校验统一入口已定位账号的密码并签发会话。 */
    AuthSession loginByUsername(long accountId, String password);

    /** 为已完成邮箱认证的账号签发会话。 */
    AuthSession loginWithVerifiedEmail(long accountId);

    /** 校验凭据后重发注册成功通知。 */
    void resendRegistrationNotice(String email, String password);

    /** 查询有效会话对应的账号身份。 */
    MerchantIdentityVO current(String token);

    /** 撤销当前会话。 */
    void logout(String token);

    /** 登录结果只向受信调用方返回令牌。 */
    record AuthSession(String token, MerchantIdentityVO identity) {
        @Override
        public String toString() {
            return "AuthSession[accountId=" + identity.accountId() + "]";
        }
    }
}
