package groupbuy.merchant.infrastructure.redis;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 令牌、邮箱与客户端地址摘要用于 Redis Key，避免在键名记录原值。 */
public final class MerchantRedisKeys {

    private MerchantRedisKeys() {
    }

    /** 返回 UTF-8 原值对应的 SHA-256 小写十六进制摘要。 */
    public static String digest(String raw) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 不可用", failure);
        }
    }
}
