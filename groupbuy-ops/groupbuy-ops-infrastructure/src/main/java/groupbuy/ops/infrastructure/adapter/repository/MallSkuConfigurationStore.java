package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.infrastructure.dao.MallSkuConfigurationDao;
import groupbuy.ops.infrastructure.dao.MallSkuConfigurationDao.EndpointWrite;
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

/** 只连接部署已批准的商城商品服务地址，库中分别保存与端点和地址绑定的凭证密文。 */
@Repository
public class MallSkuConfigurationStore implements MallSkuConfigurationRepository {
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BYTES = 16;
    private final MallSkuConfigurationDao dao;
    private final Set<String> allowedUrls;
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public MallSkuConfigurationStore(MallSkuConfigurationDao dao,
            @Value("${groupbuy.shop.sku.allowed-urls:${GROUPBUY_SHOP_SKU_ALLOWED_URLS:}}") String allowedUrls,
            @Value("${groupbuy.shop.sku.encryption-key:${GROUPBUY_SHOP_SKU_ENCRYPTION_KEY:}}") String encryptionKey) {
        this.dao = dao;
        this.allowedUrls = Arrays.stream(allowedUrls.split(",")).map(String::strip)
                .filter(url -> !url.isEmpty()).collect(Collectors.toUnmodifiableSet());
        this.key = configuredKey(encryptionKey);
    }

    @Override
    public Optional<View> findView(String mallId) {
        return Optional.ofNullable(dao.findSettings(mallId))
                .map(settings -> new View(settings.searchUrl(), settings.verifyUrl(), settings.searchCredentialConfigured(),
                        settings.verifyCredentialConfigured(), settings.searchBearerEnabled(), settings.verifyBearerEnabled(),
                        settings.legacySharedCredential()));
    }

    @Override
    public void save(String mallId, EndpointChange search, EndpointChange verify, boolean legacySharedMode) {
        dao.save(mallId, write(mallId, search, false), write(mallId, verify, true), legacySharedMode);
    }

    private EndpointWrite write(String mallId, EndpointChange endpoint, boolean verify) {
        if (endpoint == null) {
            return new EndpointWrite(null, null, false, true, false);
        }
        String url = endpoint.url();
        String credential = endpoint.credential();
        if ((url != null && !isAllowed(url)) || (credential != null && (url == null || credential.length() < 32
                || credential.length() > 512 || !credential.matches("[A-Za-z0-9._~+/-]+=*")))) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "商品服务地址或凭证不符合接入要求");
        }
        if (credential == null) {
            return new EndpointWrite(url, null, endpoint.bearerEnabled(), endpoint.retainCredential(), true);
        }
        if (key == null) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "商品服务配置暂不可用");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] ciphertext = cipher(Cipher.ENCRYPT_MODE, endpointBinding(mallId, url, verify), nonce)
                    .doFinal(credential.getBytes(StandardCharsets.UTF_8));
            return new EndpointWrite(url, ByteBuffer.allocate(nonce.length + ciphertext.length)
                    .put(nonce).put(ciphertext).array(), endpoint.bearerEnabled(), false, true);
        } catch (GeneralSecurityException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "商品服务配置暂不可用");
        }
    }

    /** 按本次调用端点重新校验地址并按有效开关取出对应凭证。 */
    public Destination destination(String mallId, boolean verify) {
        var stored = dao.find(mallId);
        if (stored == null) {
            throw ShopSkuPort.unavailable();
        }
        String url = verify ? stored.verifyUrl() : stored.searchUrl();
        if (!isAllowed(url)) {
            throw ShopSkuPort.unavailable();
        }
        URI destination = URI.create(url);
        if (!(verify ? stored.verifyBearerEnabled() : stored.searchBearerEnabled())) {
            return new Destination(destination, null);
        }
        byte[] credential = verify ? stored.verifyCredential() : stored.searchCredential();
        if (key == null || credential == null || credential.length <= NONCE_BYTES + TAG_BYTES) {
            throw ShopSkuPort.unavailable();
        }
        boolean legacy = verify ? stored.verifyCredentialLegacy() : stored.searchCredentialLegacy();
        String binding = endpointBinding(mallId, url, verify);
        if (legacy) {
            // 历史密文绑定迁移前的两个地址。端点一旦换址，旧凭证不得继续发送。
            if (!url.equals(verify ? stored.legacyVerifyUrl() : stored.legacySearchUrl())) {
                throw ShopSkuPort.unavailable();
            }
            binding = "mall-sku-service\n" + mallId + "\n" + stored.legacySearchUrl() + "\n" + stored.legacyVerifyUrl();
        }
        var packed = ByteBuffer.wrap(credential);
        byte[] nonce = new byte[NONCE_BYTES];
        packed.get(nonce);
        byte[] ciphertext = new byte[packed.remaining()];
        packed.get(ciphertext);
        try {
            byte[] decoded = cipher(Cipher.DECRYPT_MODE, binding, nonce).doFinal(ciphertext);
            return new Destination(destination, new String(decoded, StandardCharsets.UTF_8));
        } catch (GeneralSecurityException failure) {
            throw ShopSkuPort.unavailable();
        }
    }

    private static String endpointBinding(String mallId, String url, boolean verify) {
        return (verify ? "mall-sku-service-verify" : "mall-sku-service-search") + "\n" + mallId + "\n" + url;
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
            URI uri = URI.create(url);
            return "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getRawUserInfo() == null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private Cipher cipher(int mode, String binding, byte[] nonce)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BYTES * Byte.SIZE, nonce));
        cipher.updateAAD(binding.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private static SecretKeySpec configuredKey(String encoded) {
        if (encoded.isBlank()) {
            return null;
        }
        try {
            byte[] raw = Base64.getDecoder().decode(encoded);
            if (raw.length == 32) {
                return new SecretKeySpec(raw, "AES");
            }
        } catch (IllegalArgumentException ignored) {
            // 配置错误不包含密钥原文。
        }
        throw new IllegalArgumentException("商品服务加密密钥须为 32 字节的 Base64 编码");
    }

    /** 仅供商城商品服务请求使用。 */
    public record Destination(URI uri, String credential) {
        @Override
        public String toString() {
            return "SkuServiceDestination[credential=protected]";
        }
    }
}
