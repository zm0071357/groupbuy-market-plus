package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopContactProofPort;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

/** Redis 保存用途隔离的商铺联系人凭证，有效期为十分钟。 */
@MerchantFeatureComponent
@Component
public class RedisShopContactProofPort implements IShopContactProofPort {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Duration VALIDITY = Duration.ofMinutes(10);

    @Resource
    private RedissonClient merchantRedis;

    @Override
    public String issue(Purpose purpose, long accountId, String verifiedEmail) {
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        if (!entry(purpose, token).setIfAbsent(accountId + ":" + verifiedEmail, VALIDITY)) {
            throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
        }
        return token;
    }

    @Override
    public Optional<Proof> find(Purpose purpose, String token) {
        if (token == null || !TOKEN.matcher(token).matches()) {
            return Optional.empty();
        }
        String value = entry(purpose, token).get();
        if (value == null) {
            return Optional.empty();
        }
        int separator = value.indexOf(':');
        return Optional.of(new Proof(Long.parseLong(value.substring(0, separator)), value.substring(separator + 1)));
    }

    private RBucket<String> entry(Purpose purpose, String token) {
        return merchantRedis.getBucket("merchant:shop-proof:" + purpose.name() + ":" + MerchantRedisKeys.digest(token),
                StringCodec.INSTANCE);
    }
}
