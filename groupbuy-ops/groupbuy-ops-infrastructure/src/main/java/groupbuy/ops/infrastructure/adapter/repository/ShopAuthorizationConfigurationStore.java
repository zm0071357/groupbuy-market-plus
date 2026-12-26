package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.ShopAuthorizationConfigurationRepository;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.infrastructure.dao.ShopAuthorizationConfigurationDao;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** 将核验地址限制在部署批准的范围，并加密存储服务凭证。 */
@Repository
public class ShopAuthorizationConfigurationStore implements ShopAuthorizationConfigurationRepository {
    private static final int NONCE_BYTES = 12;
    private final ShopAuthorizationConfigurationDao dao;
    private final SecretKeySpec key;
    private final Set<String> allowedUrls;
    private final SecureRandom random = new SecureRandom();

    public ShopAuthorizationConfigurationStore(ShopAuthorizationConfigurationDao dao,
            @Value("${groupbuy.shop.sso.verification.allowed-urls:}") String allowedUrls,
            @Value("${groupbuy.shop.sso.verification.encryption-key:}") String encryptionKey) {
        this.dao = dao;
        this.allowedUrls = Arrays.stream(allowedUrls.split(",")).map(String::strip)
                .filter(url -> !url.isEmpty()).collect(Collectors.toUnmodifiableSet());
        if (encryptionKey.isBlank()) {
            key = null;
        } else {
            byte[] raw = Base64.getDecoder().decode(encryptionKey);
            if (raw.length != 32) {
                throw new IllegalArgumentException("店铺核验加密密钥须为 32 字节的 Base64 编码");
            }
            key = new SecretKeySpec(raw, "AES");
        }
    }

    @Override
    public Optional<View> findView(String mallId) {
        return Optional.ofNullable(dao.findSettings(mallId))
                .map(settings -> new View(settings.verificationUrl(), settings.credentialConfigured(), settings.bearerEnabled()));
    }

    @Override
    public void save(String mallId, String verificationUrl, String credential, boolean bearerEnabled,
                     boolean retainCredential) {
        if (!isAllowed(verificationUrl) || (credential != null && (credential.length() < 32
                || credential.length() > 512 || !credential.matches("[A-Za-z0-9._~+/-]+=*")))) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "店铺授权核验地址或凭证不符合接入要求");
        }
        if (credential == null) {
            dao.save(mallId, verificationUrl, null, bearerEnabled, retainCredential);
            return;
        }
        if (key == null) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "授权核验配置暂不可用");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, mallId, verificationUrl, nonce)
                    .doFinal(credential.getBytes(StandardCharsets.UTF_8));
            dao.save(mallId, verificationUrl, ByteBuffer.allocate(nonce.length + encrypted.length)
                    .put(nonce).put(encrypted).array(), bearerEnabled, false);
        } catch (GeneralSecurityException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "授权核验配置暂不可用");
        }
    }

    /** 供出站调用读取，重新检查当前部署允许的目标。 */
    public Destination destination(String mallId) {
        var stored = dao.find(mallId);
        if (stored == null || !isAllowed(stored.verificationUrl())) {
            throw ShopSsoException.unavailable();
        }
        URI uri = URI.create(stored.verificationUrl());
        if (!stored.effectiveBearerEnabled()) {
            return new Destination(uri, null);
        }
        if (key == null || stored.credential() == null || stored.credential().length <= NONCE_BYTES + 16) {
            throw ShopSsoException.unavailable();
        }
        var packed = ByteBuffer.wrap(stored.credential());
        byte[] nonce = new byte[NONCE_BYTES];
        packed.get(nonce);
        byte[] ciphertext = new byte[packed.remaining()];
        packed.get(ciphertext);
        try {
            String credential = new String(cipher(Cipher.DECRYPT_MODE, mallId, stored.verificationUrl(), nonce)
                    .doFinal(ciphertext), StandardCharsets.UTF_8);
            return new Destination(uri, credential);
        } catch (GeneralSecurityException failure) {
            throw ShopSsoException.unavailable();
        }
    }

    @Override
    public boolean allowsAddress(String mallId, String url) {
        return isAllowed(url);
    }

    private boolean isAllowed(String url) {
        if (url == null || url.length() > 1024 || !allowedUrls.contains(url)) {
            return false;
        }
        try {
            var uri = URI.create(url);
            return "https".equals(uri.getScheme()) && uri.getHost() != null
                    && uri.getRawUserInfo() == null && uri.getRawFragment() == null && uri.getRawQuery() == null;
        } catch (IllegalArgumentException failure) {
            return false;
        }
    }

    private Cipher cipher(int mode, String mallId, String url, byte[] nonce) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(128, nonce));
        cipher.updateAAD((mallId + "\n" + url).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    /** 仅供核验客户端使用的地址和凭证。 */
    public record Destination(URI uri, String credential) {
        @Override
        public String toString() {
            return "Destination[credential=protected]";
        }
    }
}
