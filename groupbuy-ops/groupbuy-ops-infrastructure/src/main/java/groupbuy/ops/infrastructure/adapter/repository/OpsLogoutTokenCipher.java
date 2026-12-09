package groupbuy.ops.infrastructure.adapter.repository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** 使用部署侧密钥加封退出任务中的会话令牌。 */
@Component
final class OpsLogoutTokenCipher {

    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();
    private SecretKey key;

    @Value("${groupbuy.ops.logout.encryption-key:}")
    void configure(String encodedKey) {
        if (encodedKey.isBlank()) {
            return;
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(encodedKey);
        } catch (IllegalArgumentException failure) {
            throw invalidKey();
        }
        if (decoded.length != KEY_BYTES) {
            throw invalidKey();
        }
        key = new SecretKeySpec(decoded, "AES");
    }

    String taskId(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("无法计算运营退出任务标识", failure);
        }
    }

    byte[] encrypt(String taskId, long actorId, String token) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] ciphertext = cipher(Cipher.ENCRYPT_MODE, taskId, actorId, nonce)
                    .doFinal(token.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(nonce.length + ciphertext.length).put(nonce).put(ciphertext).array();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("无法加封运营退出令牌", failure);
        }
    }

    String decrypt(String taskId, long actorId, byte[] protectedToken) {
        if (protectedToken == null || protectedToken.length <= NONCE_BYTES + TAG_BITS / Byte.SIZE) {
            throw new IllegalStateException("运营退出令牌密文不完整");
        }
        var encoded = ByteBuffer.wrap(protectedToken);
        byte[] nonce = new byte[NONCE_BYTES];
        encoded.get(nonce);
        byte[] ciphertext = new byte[encoded.remaining()];
        encoded.get(ciphertext);
        try {
            byte[] raw = cipher(Cipher.DECRYPT_MODE, taskId, actorId, nonce).doFinal(ciphertext);
            return new String(raw, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("无法解封运营退出令牌", failure);
        }
    }

    private Cipher cipher(int mode, String taskId, long actorId, byte[] nonce) throws GeneralSecurityException {
        if (key == null) {
            throw new IllegalStateException("未配置运营退出令牌加密密钥");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD((taskId + ':' + actorId).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private static IllegalArgumentException invalidKey() {
        return new IllegalArgumentException("运营退出令牌加密密钥须为 32 字节的 Base64 编码");
    }
}
