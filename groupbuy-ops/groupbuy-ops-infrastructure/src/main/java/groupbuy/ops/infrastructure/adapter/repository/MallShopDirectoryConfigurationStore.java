package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallShopDirectoryConfigurationRepository;
import groupbuy.ops.domain.mall.operations.adapter.port.MallShopDirectoryPort;
import groupbuy.ops.infrastructure.dao.MallShopDirectoryConfigurationDao;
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

/** 使用部署允许的店铺资料服务地址，凭证密文与商城及该地址绑定。 */
@Repository
public class MallShopDirectoryConfigurationStore implements MallShopDirectoryConfigurationRepository {
    private static final int NONCE_BYTES = 12;
    private final MallShopDirectoryConfigurationDao dao;
    private final SecretKeySpec key;
    private final Set<String> allowedUrls;
    private final SecureRandom random = new SecureRandom();

    public MallShopDirectoryConfigurationStore(MallShopDirectoryConfigurationDao dao,
            @Value("${groupbuy.mall.shop-directory.allowed-urls:${GROUPBUY_MALL_SHOP_DIRECTORY_ALLOWED_URLS:}}") String allowedUrls,
            @Value("${groupbuy.mall.shop-directory.encryption-key:${GROUPBUY_MALL_SHOP_DIRECTORY_ENCRYPTION_KEY:}}") String encryptionKey) {
        this.dao = dao;
        this.allowedUrls = Arrays.stream(allowedUrls.split(",")).map(String::strip)
                .filter(url -> !url.isEmpty()).collect(Collectors.toUnmodifiableSet());
        if (encryptionKey.isBlank()) {
            key = null;
        } else {
            byte[] raw;
            try {
                raw = Base64.getDecoder().decode(encryptionKey);
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("店铺资料服务加密密钥须为 32 字节的 Base64 编码");
            }
            if (raw.length != 32) {
                throw new IllegalArgumentException("店铺资料服务加密密钥须为 32 字节的 Base64 编码");
            }
            key = new SecretKeySpec(raw, "AES");
        }
    }

    @Override
    public Optional<View> findView(String mallId) {
        return Optional.ofNullable(dao.findSettings(mallId))
                .map(settings -> new View(settings.directoryUrl(), settings.credentialConfigured(), settings.bearerEnabled()));
    }

    @Override
    public void save(String mallId, String directoryUrl, String credential, boolean bearerEnabled,
                     boolean retainCredential) {
        if (!isAllowed(directoryUrl) || (credential != null && (credential.length() < 32
                || credential.length() > 512 || !credential.matches("[A-Za-z0-9._~+/-]+=*")))) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "店铺资料服务地址或凭证不符合接入要求");
        }
        if (credential == null) {
            dao.save(mallId, directoryUrl, null, bearerEnabled, retainCredential);
            return;
        }
        if (key == null) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "店铺资料服务配置暂不可用");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, mallId, directoryUrl, nonce)
                    .doFinal(credential.getBytes(StandardCharsets.UTF_8));
            dao.save(mallId, directoryUrl, ByteBuffer.allocate(nonce.length + encrypted.length)
                    .put(nonce).put(encrypted).array(), bearerEnabled, false);
        } catch (GeneralSecurityException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "店铺资料服务配置暂不可用");
        }
    }

    /** 供出站调用读取，重新检查当前部署允许的目标。 */
    public Destination destination(String mallId) {
        var stored = dao.find(mallId);
        if (stored == null || !isAllowed(stored.directoryUrl())) {
            throw MallShopDirectoryPort.unavailable();
        }
        URI uri = URI.create(stored.directoryUrl());
        if (!stored.effectiveBearerEnabled()) {
            return new Destination(uri, null);
        }
        if (key == null || stored.credential() == null || stored.credential().length <= NONCE_BYTES + 16) {
            throw MallShopDirectoryPort.unavailable();
        }
        var packed = ByteBuffer.wrap(stored.credential());
        byte[] nonce = new byte[NONCE_BYTES];
        packed.get(nonce);
        byte[] ciphertext = new byte[packed.remaining()];
        packed.get(ciphertext);
        try {
            String credential = new String(cipher(Cipher.DECRYPT_MODE, mallId, stored.directoryUrl(), nonce)
                    .doFinal(ciphertext), StandardCharsets.UTF_8);
            return new Destination(uri, credential);
        } catch (GeneralSecurityException failure) {
            throw MallShopDirectoryPort.unavailable();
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
        cipher.updateAAD(("mall-shop-directory\n" + mallId + "\n" + url).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    /** 仅供商城店铺资料出站请求使用的地址和凭证。 */
    public record Destination(URI uri, String credential) {
        @Override
        public String toString() {
            return "Destination[credential=protected]";
        }
    }
}
