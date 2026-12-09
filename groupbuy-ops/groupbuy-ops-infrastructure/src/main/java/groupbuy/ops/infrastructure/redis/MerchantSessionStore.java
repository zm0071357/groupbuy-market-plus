package groupbuy.ops.infrastructure.redis;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** 持久化账号会话，Redis Key 仅包含凭证摘要。 */
@MerchantFeatureComponent
@Component
public class MerchantSessionStore {

    private static final String KEY_PREFIX = "merchant:session:";

    @Resource
    private RedissonClient merchantRedis;

    /** 在凭证未占用时保存账号身份和有效期。 */
    public boolean save(String token, long accountId, Duration lifetime) {
        return entry(token).setIfAbsent(Long.toString(accountId), lifetime);
    }

    /** 取出尚未过期的账号标识。 */
    public String find(String token) {
        return entry(token).get();
    }

    /** 删除单个会话，保留其他设备上的登录态。 */
    public void delete(String token) {
        entry(token).delete();
    }

    private RBucket<String> entry(String token) {
        return merchantRedis.getBucket(KEY_PREFIX + MerchantRedisKeys.digest(token), StringCodec.INSTANCE);
    }
}
