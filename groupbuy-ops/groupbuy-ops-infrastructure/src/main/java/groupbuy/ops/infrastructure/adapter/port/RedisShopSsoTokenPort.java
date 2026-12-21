package groupbuy.ops.infrastructure.adapter.port;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession.Grant;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsTokenPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.model.valobj.ShopSsoGrant;
import groupbuy.ops.domain.shop.access.adapter.port.ShopSsoTokenPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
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

/** 暂存一次性跳转凭证和按用途隔离的工作区会话，Redis 键只含相应凭证摘要。 */
@Component
@MerchantFeatureComponent
public class RedisShopSsoTokenPort implements ShopSsoTokenPort, MallOperationsTokenPort {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final String LAUNCH_PREFIX = "merchant:{shop-sso}:launch:";
    private static final String WORKSPACE_PREFIX = "merchant:{shop-sso}:workspace:";
    private static final String OPERATIONS_LAUNCH_PREFIX = "merchant:{mall-operations-sso}:launch:";
    private static final String OPERATIONS_WORKSPACE_PREFIX = "merchant:{mall-operations-sso}:workspace:";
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
        return issueLaunch(LAUNCH_PREFIX, grant);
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
        exchange(LAUNCH_PREFIX, WORKSPACE_PREFIX, launchCode, workspaceToken, session);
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

    @Override
    public String issueOperationsLaunch(Grant grant) {
        return issueLaunch(OPERATIONS_LAUNCH_PREFIX, grant);
    }

    @Override
    public Optional<Grant> findOperationsLaunch(String launchCode) {
        return read(OPERATIONS_LAUNCH_PREFIX, launchCode, Grant.class);
    }

    @Override
    public void exchangeOperations(String launchCode, String workspaceToken, MallOperationsSession session) {
        exchange(OPERATIONS_LAUNCH_PREFIX, OPERATIONS_WORKSPACE_PREFIX, launchCode, workspaceToken, session);
    }

    @Override
    public Optional<MallOperationsSession> findOperationsSession(String workspaceToken) {
        return read(OPERATIONS_WORKSPACE_PREFIX, workspaceToken, MallOperationsSession.class);
    }

    @Override
    public void renewOperations(String workspaceToken) {
        if (valid(workspaceToken)) {
            entry(OPERATIONS_WORKSPACE_PREFIX, workspaceToken).expire(WORKSPACE_TTL);
        }
    }

    @Override
    public void revokeOperations(String workspaceToken) {
        if (valid(workspaceToken)) {
            entry(OPERATIONS_WORKSPACE_PREFIX, workspaceToken).delete();
        }
    }

    private String issueLaunch(String prefix, Object grant) {
        String token = token();
        if (!entry(prefix, token).setIfAbsent(write(grant), LAUNCH_TTL)) {
            throw ShopSsoException.workspaceUnavailable();
        }
        return token;
    }

    private void exchange(String launchPrefix, String workspacePrefix, String launchCode,
                          String workspaceToken, Object session) {
        Long result = merchantRedis.getScript(StringCodec.INSTANCE).eval(
                RScript.Mode.READ_WRITE, EXCHANGE, RScript.ReturnType.INTEGER,
                List.of(key(launchPrefix, launchCode), key(workspacePrefix, workspaceToken)),
                write(session), Long.toString(WORKSPACE_TTL.toMillis()));
        if (Long.valueOf(0).equals(result)) {
            throw ShopSsoException.launchInvalid();
        }
        if (!Long.valueOf(1).equals(result)) {
            throw ShopSsoException.workspaceUnavailable();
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
