package groupbuy.market.plus.infrastructure.gateway;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.TypeReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/** 部署侧主密钥只用于保护存储，签名密钥按商城和生成版本绑定。 */
@Component
public class WebhookKeyCipher {
    private final SecretKeySpec master;
    private final Map<String, byte[]> legacy = new HashMap<>();
    private final SecureRandom random = new SecureRandom();

    public WebhookKeyCipher(@Value("${GROUPBUY_WEBHOOK_MASTER_KEY:}") String configuredMaster,
                            @Value("${GROUPBUY_MALL_WEBHOOK_SIGNING_KEYS:}") String configuredKeys) {
        try {
            byte[] raw = configuredMaster.isBlank() ? null : Base64.getDecoder().decode(configuredMaster);
            if (raw != null && raw.length != 32) throw new IllegalArgumentException();
            master = raw == null ? null : new SecretKeySpec(raw, "AES");
            if (!configuredKeys.isBlank()) {
                Map<String, String> keys = JSON.parseObject(configuredKeys, new TypeReference<Map<String, String>>() {});
                keys.forEach((id, value) -> {
                    byte[] key = Base64.getDecoder().decode(value);
                    if (key.length < 32) throw new IllegalArgumentException();
                    legacy.put(id, key);
                });
            }
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("商城回调主密钥或历史签名密钥配置格式无效");
        }
    }

    /** 未配置主密钥时允许沿用部署侧签名，禁用自助写入。 */
    public boolean ready() { return master != null; }

    /** 兼容尚未启用托管密钥的商城。 */
    public byte[] legacyKey(String mallId) {
        byte[] key = legacy.get(mallId);
        return key == null ? null : key.clone();
    }

    /** 每次生成独立随机数，按随机数、密文和认证标签存储。 */
    public String encrypt(String mallId, int version, byte[] key) {
        byte[] iv = new byte[12];
        random.nextBytes(iv);
        byte[] ciphertext = transform(Cipher.ENCRYPT_MODE, mallId, version, iv, key);
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + ciphertext.length)
                .put(iv).put(ciphertext).array());
    }

    /** 数据异常时终止本次发送，禁止回退到旧密钥。 */
    public byte[] decrypt(String mallId, int version, String sealed) {
        try {
            ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(sealed));
            if (buffer.remaining() != 60) throw new IllegalArgumentException();
            byte[] iv = new byte[12];
            byte[] ciphertext = new byte[48];
            buffer.get(iv).get(ciphertext);
            return transform(Cipher.DECRYPT_MODE, mallId, version, iv, ciphertext);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("回调密文格式错误");
        }
    }

    private byte[] transform(int mode, String mallId, int version, byte[] iv, byte[] input) {
        if (master == null) throw new IllegalStateException("回调主密钥未配置");
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, master, new GCMParameterSpec(128, iv));
            cipher.updateAAD((mallId + ":" + version).getBytes(StandardCharsets.US_ASCII));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("回调密钥保护操作失败", failure);
        }
    }
}
