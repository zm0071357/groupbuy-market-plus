package groupbuy.market.plus.infrastructure.adapter.repository;

import groupbuy.market.plus.domain.tag.adapter.repository.TagRepository;
import groupbuy.market.plus.types.utils.ModuloUtil;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBitSet;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

@Slf4j
@Service
public class TagRepositoryImpl implements TagRepository {

    /**
     * 人群标签 bitmap key 版本后缀 - bitmap 下标范围调整后与旧数据隔离，避免新旧下标混用误判
     */
    private static final String BITMAP_KEY_VERSION = "_v2";

    @Resource
    private RedissonClient redissonClient;

    @Override
    public boolean isTagCrowdUser(String tagId, String userId) {
        RBitSet bitSet = redissonClient.getBitSet(getBitmapKey(tagId));
        // 标签 Bitmap 缺失时按不在标签内处理，避免误放开限定人群的优惠
        if (!bitSet.isExists()) {
            log.warn("人群标签数据不存在，按不在标签内处理，tagId：{}", tagId);
            return false;
        }
        return bitSet.get(ModuloUtil.getIndexFromUserId(userId));
    }

    @Override
    public boolean isTagCrowdExists(String tagId) {
        return redissonClient.getBitSet(getBitmapKey(tagId)).isExists();
    }

    private String getBitmapKey(String tagId) {
        return tagId + BITMAP_KEY_VERSION;
    }

}
