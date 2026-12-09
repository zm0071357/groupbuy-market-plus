package groupbuy.merchant.domain.account.adapter.port;

import groupbuy.merchant.domain.account.model.valobj.VerificationPurpose;
import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;

/** 按业务用途生成和校验验证码摘要，摘要使用部署侧密钥保护。 */
public interface VerificationDigestPort {
    RegistrationCode create(VerificationPurpose purpose, String email, String scope, String code);

    boolean matches(VerificationPurpose purpose, String email, String scope, String code, RegistrationCode expected);
}
