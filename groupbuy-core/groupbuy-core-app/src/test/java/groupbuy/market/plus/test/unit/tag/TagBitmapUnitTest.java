package groupbuy.market.plus.test.unit.tag;

import groupbuy.market.plus.infrastructure.adapter.repository.TagRepositoryImpl;
import groupbuy.market.plus.types.utils.ModuloUtil;
import org.junit.Assert;
import org.junit.Test;
import org.redisson.api.RBitSet;
import org.redisson.api.RedissonClient;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 人群标签 Bitmap 单元测试，覆盖用户下标范围和读取使用的 Key 版本。
 */
public class TagBitmapUnitTest {

    @Test
    public void test_index_range() {
        for (int i = 0; i < 10000; i++) {
            int index = ModuloUtil.getIndexFromUserId("user" + i);
            Assert.assertTrue(index >= 0 && index < (1 << 26));
        }
    }

    @Test
    public void test_isTagCrowdUser_versionedKey() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        RBitSet bitSet = mock(RBitSet.class);
        when(redissonClient.getBitSet("RQ_1_v2")).thenReturn(bitSet);
        when(bitSet.isExists()).thenReturn(true);
        when(bitSet.get(ModuloUtil.getIndexFromUserId("user01"))).thenReturn(true);
        TagRepositoryImpl tagRepository = new TagRepositoryImpl();
        ReflectionTestUtils.setField(tagRepository, "redissonClient", redissonClient);

        Assert.assertTrue(tagRepository.isTagCrowdUser("RQ_1", "user01"));
        Assert.assertFalse(tagRepository.isTagCrowdUser("RQ_1", "user02"));
    }

}
