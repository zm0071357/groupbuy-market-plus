package groupbuy.merchant.domain.account.adapter.port;

import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;

/** 生成注册验证码摘要并校验提交内容，摘要使用部署侧密钥保护。 */
public interface VerificationDigestPort {
    RegistrationCode create(String email, String code);

    boolean matches(String email, String code, RegistrationCode expected);
}
