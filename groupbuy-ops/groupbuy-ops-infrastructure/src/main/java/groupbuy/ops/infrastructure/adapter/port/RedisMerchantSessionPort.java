package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.domain.account.adapter.port.IMerchantSessionPort;
import groupbuy.ops.infrastructure.redis.MerchantSessionStore;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/** 签发随机 Bearer 凭证，服务端独立存放账号和会话有效期。 */
@MerchantFeatureComponent
@Component
public class RedisMerchantSessionPort implements IMerchantSessionPort {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");

    @Resource
    private MerchantSessionStore store;
    @Value("${groupbuy.merchant.session.validity-hours:8}")
    private int validityHours;

    @PostConstruct
    void validateSettings() {
        if (validityHours < 1) {
            throw new IllegalStateException("商家会话有效期必须大于零");
        }
    }

    @Override
    public String issue(long accountId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        if (!store.save(token, accountId, Duration.ofHours(validityHours))) {
            throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
        }
        return token;
    }

    @Override
    public OptionalLong accountId(String token) {
        if (token == null || !TOKEN.matcher(token).matches()) {
            return OptionalLong.empty();
        }
        String stored = store.find(token);
        return stored == null ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(stored));
    }

    @Override
    public void revoke(String token) {
        if (token != null && TOKEN.matcher(token).matches()) {
            store.delete(token);
        }
    }
}
