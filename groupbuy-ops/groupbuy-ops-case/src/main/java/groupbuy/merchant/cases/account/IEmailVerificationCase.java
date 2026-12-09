package groupbuy.merchant.cases.account;

import groupbuy.merchant.domain.account.model.valobj.MerchantIdentity;
import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;
import groupbuy.merchant.domain.account.model.valobj.VerificationPurpose;

import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** 受理发码、校验验证码并协调认证动作。 */
public interface IEmailVerificationCase {
    /** 按用途受理发码并返回重发等待秒数。 */
    int send(VerificationPurpose purpose, String email, String scope, String clientIp, BooleanSupplier eligible);

    /** 校验并在对应锁内执行业务动作。 */
    <T> T withVerifiedCode(VerificationPurpose purpose, String email, String scope, String plaintext,
                           Function<RegistrationCode, T> action);

    /** 消费本次已使用的验证码。 */
    void consume(VerificationPurpose purpose, String email, RegistrationCode code);

    /** 发送已建立账号的注册通知。 */
    void welcome(MerchantIdentity identity, boolean resend);
}
