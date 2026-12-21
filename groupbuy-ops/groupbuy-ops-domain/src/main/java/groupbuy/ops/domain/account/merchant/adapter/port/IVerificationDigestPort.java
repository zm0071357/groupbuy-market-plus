package groupbuy.ops.domain.account.merchant.adapter.port;

import groupbuy.ops.domain.account.merchant.model.valobj.VerificationPurposeEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.RegistrationCodeVO;

/** 按业务用途生成和校验验证码摘要，摘要使用部署侧密钥保护。 */
public interface IVerificationDigestPort {
    RegistrationCodeVO create(VerificationPurposeEnum purpose, String email, String scope, String code);

    boolean matches(VerificationPurposeEnum purpose, String email, String scope, String code, RegistrationCodeVO expected);
}
