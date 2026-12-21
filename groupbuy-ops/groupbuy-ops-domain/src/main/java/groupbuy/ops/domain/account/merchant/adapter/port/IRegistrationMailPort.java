package groupbuy.ops.domain.account.merchant.adapter.port;

import groupbuy.ops.domain.account.merchant.model.valobj.VerificationPurposeEnum;
/** 发送开放平台验证码和注册成功通知。 */
public interface IRegistrationMailPort {
    /** 发送指定用途的验证码。 */
    void send(VerificationPurposeEnum purpose, String email, String verificationCode, long validityMinutes);

    /** 发送已创建账号的登录名。 */
    void sendWelcome(String email, String username);
}
