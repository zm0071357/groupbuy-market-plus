package groupbuy.market.plus.infrastructure.gateway;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.CustomerProfileConfigurationDao;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 校验部署允许的地址，并读取与商城和地址绑定的凭证。 */
@Slf4j
@Component
public class CustomerProfileConfigurationReader {
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BYTES = 16;
    private static final int MAX_CREDENTIAL_LENGTH = 512;
    private static final Pattern BEARER_TOKEN = Pattern.compile("[A-Za-z0-9._~+/\\-]+=*");

    private final CustomerProfileConfigurationDao dao;
    private final Set<String> allowedEntries;
    private final SecretKeySpec key;

    public CustomerProfileConfigurationReader(CustomerProfileConfigurationDao dao,
            @Value("${groupbuy.mall.customer-profile.allowed-urls:${GROUPBUY_MALL_CUSTOMER_PROFILE_ALLOWED_URLS:}}") String allowedUrls,
            @Value("${groupbuy.mall.customer-profile.encryption-key:${GROUPBUY_MALL_CUSTOMER_PROFILE_ENCRYPTION_KEY:}}") String encryptionKey) {
        this.dao = dao;
        this.allowedEntries = Arrays.stream(allowedUrls.split(",")).map(String::strip)
                .filter(url -> !url.isEmpty()).collect(Collectors.toUnmodifiableSet());
        this.key = configuredKey(encryptionKey);
    }

    /** 每次读取当前商城配置。地址无效或启用 Bearer 后无法读取有效凭证时返回空。 */
    public Optional<Destination> find(String mallId) {
        if (!ActivityOwnerVO.isValidMallId(mallId)) {
            return Optional.empty();
        }
        try {
            var stored = dao.find(mallId);
            if (stored == null) {
                return Optional.empty();
            }
            HttpUrl url = allowedDestination(mallId, stored.profileUrl());
            if (url == null) {
                return Optional.empty();
            }
            if (!stored.bearerEnabled()) {
                // 保留的凭证只在重新开启时使用。
                return Optional.of(new Destination(url, ""));
            }
            byte[] packed = stored.credentialCiphertext();
            if (key == null || packed == null || packed.length < NONCE_BYTES + TAG_BYTES + 32
                    || packed.length > NONCE_BYTES + TAG_BYTES + MAX_CREDENTIAL_LENGTH) {
                return Optional.empty();
            }

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BYTES * Byte.SIZE, packed, 0, NONCE_BYTES));
            cipher.updateAAD(("mall-customer-profile\n" + mallId + "\n" + stored.profileUrl()).getBytes(StandardCharsets.UTF_8));
            String credential = new String(cipher.doFinal(packed, NONCE_BYTES, packed.length - NONCE_BYTES), StandardCharsets.UTF_8);
            if (!BEARER_TOKEN.matcher(credential).matches()) {
                return Optional.empty();
            }
            return Optional.of(new Destination(url, credential));
        } catch (DataAccessException | GeneralSecurityException failure) {
            log.warn("商城账号资料查询配置不可用，商城：{}，类型：{}", mallId, failure.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private HttpUrl allowedDestination(String mallId, String url) {
        if (url == null || !allowedEntries.contains(mallId + "=" + url) || url.length() > 1024) {
            return null;
        }
        try {
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                    || uri.getPort() == 0 || uri.getPort() > 65535
                    || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                return null;
            }
            return HttpUrl.parse(url);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static SecretKeySpec configuredKey(String value) {
        try {
            byte[] bytes = Base64.getDecoder().decode(value);
            return bytes.length == 32 ? new SecretKeySpec(bytes, "AES") : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /** 只供单次出站请求使用的商城服务配置，关闭 Bearer 时凭证为空字符串。 */
    public record Destination(HttpUrl url, String credential) {
        @Override
        public String toString() {
            return "Destination[redacted]";
        }
    }
}
