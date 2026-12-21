package groupbuy.ops.infrastructure.adapter.port;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.shopsso.ShopSsoException;
import groupbuy.ops.domain.shopsso.ShopSsoGrant;
import groupbuy.ops.domain.shopsso.ShopSsoTokenPort;
import groupbuy.ops.domain.shopsso.ShopWorkspaceSession;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** 暂存一次性跳转凭证和独立的单店会话，Redis 键只含相应的凭证摘要。 */
@Component
@MerchantFeatureComponent
public class RedisShopSsoTokenPort implements ShopSsoTokenPort {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final String LAUNCH_PREFIX = "merchant:{shop-sso}:launch:";
    private static final String WORKSPACE_PREFIX = "merchant:{shop-sso}:workspace:";
    private static final Duration LAUNCH_TTL = Duration.ofSeconds(LAUNCH_VALIDITY_SECONDS);
    private static final Duration WORKSPACE_TTL = Duration.ofSeconds(WORKSPACE_IDLE_TIMEOUT_SECONDS);
    // 同一 Redis 脚本检查凭证有效期、写会话、消费凭证。冲突时保留原数据。
    private static final String EXCHANGE = """
            if redis.call('EXISTS', KEYS[1]) == 0 then return 0 end
            if not redis.call('SET', KEYS[2], ARGV[1], 'PX', ARGV[2], 'NX') then return -1 end
            redis.call('DEL', KEYS[1])
            return 1
            """;

    @Resource
    private RedissonClient merchantRedis;

    @Resource
    private ObjectMapper mapper;

    @Override
    public String issueLaunch(ShopSsoGrant grant) {
        String token = token();
        if (!entry(LAUNCH_PREFIX, token).setIfAbsent(write(grant), LAUNCH_TTL)) {
            throw ShopSsoException.workspaceUnavailable();
        }
        return token;
    }

    @Override
    public Optional<ShopSsoGrant> findLaunch(String launchCode) {
        return read(LAUNCH_PREFIX, launchCode, ShopSsoGrant.class);
    }

    @Override
    public String newWorkspaceToken() {
        return token();
    }

    @Override
    public void exchange(String launchCode, String workspaceToken, ShopWorkspaceSession session) {
        Long result = merchantRedis.getScript(StringCodec.INSTANCE).eval(
                RScript.Mode.READ_WRITE, EXCHANGE, RScript.ReturnType.INTEGER,
                List.of(key(LAUNCH_PREFIX, launchCode), key(WORKSPACE_PREFIX, workspaceToken)),
                write(session), Long.toString(WORKSPACE_TTL.toMillis()));
        if (Long.valueOf(0).equals(result)) {
            throw ShopSsoException.launchInvalid();
        }
        if (!Long.valueOf(1).equals(result)) {
            throw ShopSsoException.workspaceUnavailable();
        }
    }

    @Override
    public Optional<ShopWorkspaceSession> findSession(String workspaceToken) {
        return read(WORKSPACE_PREFIX, workspaceToken, ShopWorkspaceSession.class);
    }

    @Override
    public void renew(String workspaceToken) {
        if (valid(workspaceToken)) {
            entry(WORKSPACE_PREFIX, workspaceToken).expire(WORKSPACE_TTL);
        }
    }

    @Override
    public void revoke(String workspaceToken) {
        if (valid(workspaceToken)) {
            entry(WORKSPACE_PREFIX, workspaceToken).delete();
        }
    }

    private static boolean valid(String token) {
        return token != null && TOKEN.matcher(token).matches();
    }

    private static String token() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String key(String prefix, String token) {
        return prefix + MerchantRedisKeys.digest(token);
    }

    private RBucket<String> entry(String prefix, String token) {
        return merchantRedis.getBucket(key(prefix, token), StringCodec.INSTANCE);
    }

    private String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("无法保存商铺会话", failure);
        }
    }

    private <T> Optional<T> read(String prefix, String token, Class<T> type) {
        if (!valid(token)) {
            return Optional.empty();
        }
        String value = entry(prefix, token).get();
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.readValue(value, type));
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("无法读取商铺会话", failure);
        }
    }
}
