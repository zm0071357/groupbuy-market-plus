package groupbuy.merchant.domain.account.adapter.port;

/** 发送团一团商家平台账号注册验证码。 */
public interface RegistrationMailPort {
    void send(String email, String verificationCode, long validityMinutes);
}
