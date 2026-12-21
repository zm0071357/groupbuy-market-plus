package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.infrastructure.dao.MallSkuConfigurationDao;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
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

/** 只连接部署已批准的商城商品服务地址，库中保存与两个地址绑定的凭证密文。 */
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
        return Optional.ofNullable(dao.findAddresses(mallId))
                .map(addresses -> new View(addresses.searchUrl(), addresses.verifyUrl(), true));
    }

    @Override
    public void save(String mallId, String searchUrl, String verifyUrl, String credential) {
        if (!isAllowed(searchUrl) || !isAllowed(verifyUrl) || credential == null || credential.length() < 32
                || credential.length() > 512 || !credential.matches("[A-Za-z0-9._~+/-]+=*")) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "商品服务地址或凭证不符合接入要求");
        }
        if (key == null) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "商品服务配置暂不可用");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] ciphertext = cipher(Cipher.ENCRYPT_MODE, mallId, searchUrl, verifyUrl, nonce)
                    .doFinal(credential.getBytes(StandardCharsets.UTF_8));
            dao.save(mallId, searchUrl, verifyUrl, ByteBuffer.allocate(nonce.length + ciphertext.length)
                    .put(nonce).put(ciphertext).array());
        } catch (GeneralSecurityException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "商品服务配置暂不可用");
        }
    }

    /** 取得本次调用地址和对应凭证，并重新核对部署允许的地址。 */
    public Destination destination(String mallId, boolean verify) {
        var stored = dao.find(mallId);
        if (key == null || stored == null || !isAllowed(stored.searchUrl()) || !isAllowed(stored.verifyUrl())
                || stored.credential() == null || stored.credential().length <= NONCE_BYTES + TAG_BYTES) {
            throw ShopSkuPort.unavailable();
        }
        var packed = ByteBuffer.wrap(stored.credential());
        byte[] nonce = new byte[NONCE_BYTES];
        packed.get(nonce);
        byte[] ciphertext = new byte[packed.remaining()];
        packed.get(ciphertext);
        try {
            byte[] decoded = cipher(Cipher.DECRYPT_MODE, mallId, stored.searchUrl(), stored.verifyUrl(), nonce)
                    .doFinal(ciphertext);
            return new Destination(URI.create(verify ? stored.verifyUrl() : stored.searchUrl()),
                    new String(decoded, StandardCharsets.UTF_8));
        } catch (GeneralSecurityException failure) {
            throw ShopSkuPort.unavailable();
        }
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

    private Cipher cipher(int mode, String mallId, String searchUrl, String verifyUrl, byte[] nonce)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BYTES * Byte.SIZE, nonce));
        cipher.updateAAD(("mall-sku-service\n" + mallId + "\n" + searchUrl + "\n" + verifyUrl)
                .getBytes(StandardCharsets.UTF_8));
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
