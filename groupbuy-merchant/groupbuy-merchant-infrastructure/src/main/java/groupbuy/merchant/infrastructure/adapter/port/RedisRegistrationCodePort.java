package groupbuy.merchant.infrastructure.adapter.port;

import groupbuy.merchant.domain.account.adapter.port.RegistrationCodePort;
import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;
import groupbuy.merchant.infrastructure.redis.RegistrationCodeStore;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.client.RedisException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** 将注册邮箱的并发和验证码保护交给 Redis 实现。 */
@Component
public class RedisRegistrationCodePort implements RegistrationCodePort {

    private static final Logger LOGGER = LoggerFactory.getLogger(RedisRegistrationCodePort.class);

    @Resource
    private RegistrationCodeStore store;

    @Override
    public <T> T withEmailLock(String email, Supplier<T> action) {
        RLock lock = store.emailLock(email);
        try {
            if (!lock.tryLock(3, TimeUnit.SECONDS)) {
                throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
        } catch (RedisException failure) {
            LOGGER.warn("邮箱注册操作无法取得 Redis 锁，异常类型={}", failure.getClass().getSimpleName());
            throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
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
                LOGGER.warn("邮箱注册操作释放 Redis 锁失败，异常类型={}", failure.getClass().getSimpleName());
            }
        }
    }

    @Override
    public boolean allowSendFromIp(String clientIp) {
        return store.allowSendFromIp(clientIp);
    }

    @Override
    public boolean replaceIfCooledDown(String email, RegistrationCode code) {
        return store.replaceIfCooledDown(email, code);
    }

    @Override
    public Optional<RegistrationCode> current(String email) {
        return store.current(email);
    }

    @Override
    public void recordMismatch(String email, String version) {
        store.recordMismatch(email, version);
    }

    @Override
    public void consume(String email, String version) {
        store.deleteVersion(email, version, false);
    }

    @Override
    public void discardFailedDelivery(String email, String version) {
        store.deleteVersion(email, version, true);
    }
}
