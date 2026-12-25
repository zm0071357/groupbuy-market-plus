package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.account.merchant.adapter.port.IRegistrationCodePort;
import groupbuy.ops.domain.account.merchant.model.valobj.RegistrationCodeVO;
import groupbuy.ops.domain.account.merchant.model.valobj.VerificationPurposeEnum;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** 使用 Redis 管理邮箱验证锁、验证码、冷却及发信限额。 */
@Slf4j
@MerchantFeatureComponent
@Component
public class RedisRegistrationCodePort implements IRegistrationCodePort {

    private static final String KEY_PREFIX = "merchant:registration:";
    private static final int RATE_WINDOW_SECONDS = 3600;

    private static final String TAKE_IP_QUOTA = """
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            if count >= tonumber(ARGV[1]) then return 0 end
            if redis.call('INCR', KEYS[1]) == 1 then
                redis.call('EXPIRE', KEYS[1], ARGV[2])
            end
            return 1
            """;

    // 冷却窗口、邮箱发信频率、验证码版本同时判断或更新，IP 限额独立计算。
    private static final String REPLACE_CODE = """
            if redis.call('EXISTS', KEYS[2]) == 1 then return 0 end
            local count = tonumber(redis.call('GET', KEYS[3]) or '0')
            if count >= tonumber(ARGV[5]) then return 0 end
            if redis.call('INCR', KEYS[3]) == 1 then
                redis.call('EXPIRE', KEYS[3], ARGV[6])
            end
            redis.call('HSET', KEYS[1], 'version', ARGV[1], 'digest', ARGV[2], 'wrong', 0)
            redis.call('EXPIRE', KEYS[1], ARGV[3])
            redis.call('SET', KEYS[2], ARGV[1], 'EX', ARGV[4])
            return 1
            """;

    private static final String RECORD_MISMATCH = """
            if redis.call('HGET', KEYS[1], 'version') == ARGV[1] then
                local wrong = redis.call('HINCRBY', KEYS[1], 'wrong', 1)
                if wrong >= tonumber(ARGV[2]) then redis.call('DEL', KEYS[1]) end
            end
            return 1
            """;

    private static final String DELETE_VERSION = """
            if redis.call('HGET', KEYS[1], 'version') == ARGV[1] then
                redis.call('DEL', KEYS[1])
            end
            if ARGV[2] == 'failed-delivery' and redis.call('GET', KEYS[2]) == ARGV[1] then
                redis.call('DEL', KEYS[2])
            end
            return 1
            """;

    @Resource
    private RedissonClient merchantRedis;
    @Value("${groupbuy.merchant.registration.validity-minutes:15}")
    private int validityMinutes;
    @Value("${groupbuy.merchant.registration.cooldown-seconds:60}")
    private int cooldownSeconds;
    @Value("${groupbuy.merchant.registration.email-hourly-limit:5}")
    private int emailHourlyLimit;
    @Value("${groupbuy.merchant.registration.ip-hourly-limit:30}")
    private int ipHourlyLimit;
    @Value("${groupbuy.merchant.registration.maximum-attempts:5}")
    private int maximumAttempts;

    @PostConstruct
    void validateSettings() {
        if (validityMinutes < 1 || cooldownSeconds < 1 || cooldownSeconds > TimeUnit.MINUTES.toSeconds(validityMinutes)
                || emailHourlyLimit < 1 || ipHourlyLimit < 1 || maximumAttempts < 1) {
            throw new IllegalStateException("注册验证码有效期、发送冷却及频率限额配置无效");
        }
    }

    @Override
    public <T> T withEmailLock(VerificationPurposeEnum purpose, String email, Supplier<T> action) {
        // 由 Redisson 看门狗续期，覆盖邮箱验证及注册事务提交。
        RLock lock = merchantRedis.getLock(emailPrefix(purpose, email) + "lock");
        try {
            if (!lock.tryLock(3, TimeUnit.SECONDS)) {
                throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
        } catch (RedisException failure) {
            log.warn("邮箱注册操作无法取得 Redis 锁，异常类型={}", failure.getClass().getSimpleName());
            throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
        }
        try {
            return action.get();
        } finally {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RedisException | IllegalMonitorStateException failure) {
                // 释放失败交由看门狗租期处理，保留账号写入及会话签发的原始结果。
                log.warn("邮箱注册操作释放 Redis 锁失败，异常类型={}", failure.getClass().getSimpleName());
            }
        }
    }

    /** 固定窗口限制每个来源地址的发码请求，窗口从首次请求开始计算。 */
    @Override
    public boolean allowSendFromIp(String clientIp) {
        String key = KEY_PREFIX + "ip:" + MerchantRedisKeys.digest(clientIp);
        return execute(TAKE_IP_QUOTA, List.of(key), ipHourlyLimit, RATE_WINDOW_SECONDS);
    }

    /** 使用与验证码相同的冷却间隔保护注册通知重发。 */
    @Override
    public boolean allowWelcomeResend(String email) {
        return merchantRedis.getBucket("merchant:welcome:" + MerchantRedisKeys.digest(email), StringCodec.INSTANCE)
                .setIfAbsent("1", Duration.ofSeconds(cooldownSeconds));
    }

    /** 原子地检查冷却及邮箱发信名额并保存本次验证码。 */
    @Override
    public boolean replaceIfCooledDown(VerificationPurposeEnum purpose, String email, RegistrationCodeVO code) {
        String prefix = emailPrefix(purpose, email);
        return execute(REPLACE_CODE, List.of(prefix + "code", prefix + "cooldown", prefix + "sends"),
                code.version(), code.digest(), TimeUnit.MINUTES.toSeconds(validityMinutes),
                cooldownSeconds, emailHourlyLimit, RATE_WINDOW_SECONDS);
    }

    /** 读取一个有效版本的摘要。 */
    @Override
    public Optional<RegistrationCodeVO> current(VerificationPurposeEnum purpose, String email) {
        Map<String, String> code = merchantRedis.<String, String>getMap(emailPrefix(purpose, email) + "code", StringCodec.INSTANCE)
                .getAll(Set.of("version", "digest"));
        if (code.size() != 2) {
            return Optional.empty();
        }
        return Optional.of(new RegistrationCodeVO(code.get("version"), code.get("digest")));
    }

    /** 只累计同一版本的输错次数，达到上限后删除验证码。 */
    @Override
    public void recordMismatch(VerificationPurposeEnum purpose, String email, String version) {
        execute(RECORD_MISMATCH, List.of(emailPrefix(purpose, email) + "code"), version, maximumAttempts);
    }

    @Override
    public void consume(VerificationPurposeEnum purpose, String email, String version) {
        deleteVersion(purpose, email, version, false);
    }

    @Override
    public void discardFailedDelivery(VerificationPurposeEnum purpose, String email, String version) {
        deleteVersion(purpose, email, version, true);
    }

    // 清理同一版本。失败邮件额外释放当前冷却，频率限额始终保留。
    private void deleteVersion(VerificationPurposeEnum purpose, String email, String version, boolean failedDelivery) {
        String prefix = emailPrefix(purpose, email);
        execute(DELETE_VERSION, List.of(prefix + "code", prefix + "cooldown"), version,
                failedDelivery ? "failed-delivery" : "registered");
    }

    private boolean execute(String script, List<Object> keys, Object... args) {
        Long result = merchantRedis.getScript(StringCodec.INSTANCE)
                .eval(RScript.Mode.READ_WRITE, script, RScript.ReturnType.INTEGER, keys, args);
        return Long.valueOf(1).equals(result);
    }

    private static String emailPrefix(VerificationPurposeEnum purpose, String email) {
        return "merchant:" + purpose.key() + ":{" + MerchantRedisKeys.digest(email) + "}:";
    }
}
