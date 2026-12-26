package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerProfileConfigurationRepository;
import groupbuy.ops.infrastructure.dao.MallCustomerProfileConfigurationDao;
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

/** 使用部署允许的老带新用户资格查询服务地址，凭证密文与商城及该地址绑定。 */
@Repository
public class MallCustomerProfileConfigurationStore implements MallCustomerProfileConfigurationRepository {
    private static final int NONCE_BYTES = 12;
    private final MallCustomerProfileConfigurationDao dao;
    private final SecretKeySpec key;
    private final Set<String> allowedEntries;
    private final SecureRandom random = new SecureRandom();

    public MallCustomerProfileConfigurationStore(MallCustomerProfileConfigurationDao dao,
            @Value("${groupbuy.mall.customer-profile.allowed-urls:${GROUPBUY_MALL_CUSTOMER_PROFILE_ALLOWED_URLS:}}") String allowedUrls,
            @Value("${groupbuy.mall.customer-profile.encryption-key:${GROUPBUY_MALL_CUSTOMER_PROFILE_ENCRYPTION_KEY:}}") String encryptionKey) {
        this.dao = dao;
        this.allowedEntries = Arrays.stream(allowedUrls.split(",")).map(String::strip)
                .filter(url -> !url.isEmpty()).collect(Collectors.toUnmodifiableSet());
        if (encryptionKey.isBlank()) {
            key = null;
        } else {
            byte[] raw;
            try {
                raw = Base64.getDecoder().decode(encryptionKey);
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("老带新用户资格查询服务加密密钥须为 32 字节的 Base64 编码");
            }
            if (raw.length != 32) {
                throw new IllegalArgumentException("老带新用户资格查询服务加密密钥须为 32 字节的 Base64 编码");
            }
            key = new SecretKeySpec(raw, "AES");
        }
    }

    @Override
    public Optional<View> findView(String mallId) {
        return Optional.ofNullable(dao.findSettings(mallId))
                .map(settings -> new View(settings.profileUrl(), settings.credentialConfigured(), settings.bearerEnabled()));
    }

    @Override
    public void save(String mallId, String profileUrl, String credential, boolean bearerEnabled,
                     boolean retainCredential) {
        if (!isAllowed(mallId, profileUrl) || (credential != null && (credential.length() < 32
                || credential.length() > 512 || !credential.matches("[A-Za-z0-9._~+/-]+=*")))) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "用户资格查询地址或凭证不符合接入要求");
        }
        if (credential == null) {
            dao.save(mallId, profileUrl, null, bearerEnabled, retainCredential);
            return;
        }
        if (key == null) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "老带新用户资格查询服务配置暂不可用");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] encrypted = cipher(mallId, profileUrl, nonce)
                    .doFinal(credential.getBytes(StandardCharsets.UTF_8));
            dao.save(mallId, profileUrl, ByteBuffer.allocate(nonce.length + encrypted.length)
                    .put(nonce).put(encrypted).array(), bearerEnabled, false);
        } catch (GeneralSecurityException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "老带新用户资格查询服务配置暂不可用");
        }
    }

    @Override
    public boolean allowsAddress(String mallId, String url) {
        return isAllowed(mallId, url);
    }

    private boolean isAllowed(String mallId, String url) {
        if (url == null || url.length() > 1024 || !allowedEntries.contains(mallId + "=" + url)) {
            return false;
        }
        try {
            var uri = URI.create(url);
            return "https".equals(uri.getScheme()) && uri.getHost() != null
                    && uri.getPort() <= 65535 && uri.getPort() != 0
                    && uri.getRawUserInfo() == null && uri.getRawFragment() == null && uri.getRawQuery() == null;
        } catch (IllegalArgumentException failure) {
            return false;
        }
    }

    private Cipher cipher(String mallId, String url, byte[] nonce) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
        cipher.updateAAD(("mall-customer-profile\n" + mallId + "\n" + url).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
