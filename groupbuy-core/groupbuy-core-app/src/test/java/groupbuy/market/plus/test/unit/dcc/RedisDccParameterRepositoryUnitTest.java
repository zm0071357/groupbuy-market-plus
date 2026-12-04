package groupbuy.market.plus.test.unit.dcc;

import groupbuy.market.plus.domain.configuration.model.valobj.DccParameter;
import groupbuy.market.plus.infrastructure.dcc.RedisDccParameterRepository;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class RedisDccParameterRepositoryUnitTest {

    @Test
    public void savesTheExistingRedisKeyBeforePublishingRefresh() {
        RedisDccParameterRepository repository = new RedisDccParameterRepository();
        RedissonClient redis = mock(RedissonClient.class);
        RTopic topic = mock(RTopic.class);
        @SuppressWarnings("unchecked")
        RBucket<Object> bucket = mock(RBucket.class);
        when(redis.getBucket("groupbuy_market_plus_dcc_scBlack")).thenReturn(bucket);
        ReflectionTestUtils.setField(repository, "redissonClient", redis);
        ReflectionTestUtils.setField(repository, "dccTopicPublisher", topic);

        repository.saveAndRefresh(DccParameter.SC_BLACK, "");
        var order = inOrder(bucket, topic);
        order.verify(bucket).set("");
        order.verify(topic).publish("refresh:scBlack,");
        order.verifyNoMoreInteractions();
    }

    @Test
    public void publishingFailureReportsThatValueWasSaved() {
        RedisDccParameterRepository repository = new RedisDccParameterRepository();
        RedissonClient redis = mock(RedissonClient.class);
        RTopic topic = mock(RTopic.class);
        @SuppressWarnings("unchecked")
        RBucket<Object> bucket = mock(RBucket.class);
        when(redis.getBucket("groupbuy_market_plus_dcc_cutRange")).thenReturn(bucket);
        doThrow(new IllegalStateException("Redis channel unavailable")).when(topic).publish("refresh:cutRange,");
        ReflectionTestUtils.setField(repository, "redissonClient", redis);
        ReflectionTestUtils.setField(repository, "dccTopicPublisher", topic);

        AppException failure = assertThrows(AppException.class,
                () -> repository.saveAndRefresh(DccParameter.CUT_RANGE, "0"));

        assertEquals("E0053", failure.getCode());
        var order = inOrder(bucket, topic);
        order.verify(bucket).set("0");
        order.verify(topic).publish("refresh:cutRange,");
    }
}
