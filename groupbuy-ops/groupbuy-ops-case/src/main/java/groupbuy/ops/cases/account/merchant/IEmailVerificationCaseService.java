package groupbuy.ops.cases.account.merchant;

import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.account.merchant.model.valobj.RegistrationCodeVO;
import groupbuy.ops.domain.account.merchant.model.valobj.VerificationPurposeEnum;

import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** 受理发码、校验验证码并协调认证动作。 */
public interface IEmailVerificationCaseService {
    /** 按用途受理发码并返回重发等待秒数。 */
    int send(VerificationPurposeEnum purpose, String email, String scope, String clientIp, BooleanSupplier eligible);

    /** 校验并在对应锁内执行业务动作。 */
    <T> T withVerifiedCode(VerificationPurposeEnum purpose, String email, String scope, String plaintext,
                           Function<RegistrationCodeVO, T> action);

    /** 消费本次已使用的验证码。 */
    void consume(VerificationPurposeEnum purpose, String email, RegistrationCodeVO code);

    /** 发送已建立账号的注册通知。 */
    void welcome(MerchantIdentityVO identity, boolean resend);
}
