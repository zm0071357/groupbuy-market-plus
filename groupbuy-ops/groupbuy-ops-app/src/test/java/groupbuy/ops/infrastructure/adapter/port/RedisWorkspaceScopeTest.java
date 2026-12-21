package groupbuy.ops.infrastructure.adapter.port;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.domain.shop.access.model.valobj.ShopSsoGrant;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedisWorkspaceScopeTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final RedissonClient redis = mock(RedissonClient.class);

    @Test
    void sameTokenBytesRemainIsolatedInSeparateShopAndMallNamespaces() throws Exception {
        var adapter = new RedisShopSsoTokenPort();
        ReflectionTestUtils.setField(adapter, "merchantRedis", redis);
        ReflectionTestUtils.setField(adapter, "mapper", mapper);
        String token = "a".repeat(43);
        var shopGrant = new ShopSsoGrant("mall-a", "employee", "login-a", "shop-a",
                new ShopAuthorization("ALLOWED", "VIEW", "p1", "ACTIVE", "s1", "青禾"));
        var shop = new ShopWorkspaceSession(shopGrant, "商城 A", "青禾");
        var mall = new MallOperationsSession(new MallOperationsSession.Grant("mall-a", "employee", "login-a", "p2"), "商城 A");
        String digest = MerchantRedisKeys.digest(token);
        redisValue("merchant:{shop-sso}:workspace:" + digest, mapper.writeValueAsString(shop));
        redisValue("merchant:{mall-operations-sso}:workspace:" + digest, null);

        assertThat(adapter.findSession(token)).contains(shop);
        assertThat(adapter.findOperationsSession(token)).isEmpty();

        redisValue("merchant:{shop-sso}:workspace:" + digest, null);
        redisValue("merchant:{mall-operations-sso}:workspace:" + digest, mapper.writeValueAsString(mall));
        assertThat(adapter.findSession(token)).isEmpty();
        assertThat(adapter.findOperationsSession(token)).contains(mall);
    }

    @SuppressWarnings("unchecked")
    private void redisValue(String key, String payload) {
        RBucket<String> value = mock(RBucket.class);
        when(redis.<String>getBucket(key, StringCodec.INSTANCE)).thenReturn(value);
        when(value.get()).thenReturn(payload);
    }
}
