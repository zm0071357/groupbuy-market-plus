package groupbuy.merchant.infrastructure.adapter.port;

import groupbuy.merchant.domain.account.adapter.port.VerificationDigestPort;
import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

/** 对注册用途、邮箱、验证码版本和验证码生成 HMAC-SHA-256 摘要。 */
@Component
public class HmacVerificationDigestPort implements VerificationDigestPort {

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
    public RegistrationCode create(String email, String code) {
        String version = UUID.randomUUID().toString();
        return new RegistrationCode(version, HexFormat.of().formatHex(digest(email, version, code)));
    }

    @Override
    public boolean matches(String email, String code, RegistrationCode expected) {
        return MessageDigest.isEqual(digest(email, expected.version(), code), HexFormat.of().parseHex(expected.digest()));
    }

    private byte[] digest(String email, String version, String code) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            String payload = String.join("\n", "merchant-registration", email, version, code);
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("读取注册验证码摘要失败", failure);
        }
    }
}
