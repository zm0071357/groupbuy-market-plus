package groupbuy.merchant.domain.account.adapter.port;

import groupbuy.merchant.domain.account.model.valobj.VerificationPurpose;
/** 发送开放平台验证码和注册成功通知。 */
public interface RegistrationMailPort {
    /** 发送指定用途的验证码。 */
    void send(VerificationPurpose purpose, String email, String verificationCode, long validityMinutes);

    /** 发送已创建账号的登录名。 */
    void sendWelcome(String email, String username);
}
