package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.domain.account.merchant.model.valobj.VerificationPurposeEnum;
import groupbuy.ops.domain.account.merchant.adapter.port.IVerificationDigestPort;
import groupbuy.ops.domain.account.merchant.model.valobj.RegistrationCodeVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

/** 对验证码用途、邮箱、版本和验证码生成 HMAC-SHA-256 摘要。 */
@MerchantFeatureComponent
@Component
public class HmacVerificationDigestPort implements IVerificationDigestPort {

    private static final String ALGORITHM = "HmacSHA256";
    private final SecretKeySpec key;

    public HmacVerificationDigestPort(@Value("${groupbuy.merchant.registration.hmac-key}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("商家注册验证码密钥须至少为 32 个 UTF-8 字节");
        }
        key = new SecretKeySpec(bytes, ALGORITHM);
    }

    @Override
    public RegistrationCodeVO create(VerificationPurposeEnum purpose, String email, String scope, String code) {
        String version = UUID.randomUUID().toString();
        return new RegistrationCodeVO(version, HexFormat.of().formatHex(digest(purpose, email, scope, version, code)));
    }

    @Override
    public boolean matches(VerificationPurposeEnum purpose, String email, String scope, String code, RegistrationCodeVO expected) {
        return MessageDigest.isEqual(digest(purpose, email, scope, expected.version(), code), HexFormat.of().parseHex(expected.digest()));
    }

    private byte[] digest(VerificationPurposeEnum purpose, String email, String scope, String version, String code) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            String category = "merchant-" + purpose.key();
            String payload = scope.isEmpty() ? String.join("\n", category, email, version, code)
                    : String.join("\n", category, scope, email, version, code);
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("读取注册验证码摘要失败", failure);
        }
    }
}
