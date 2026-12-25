package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.catalog.adapter.repository.MallAudienceTagRepository;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.infrastructure.dao.MallAudienceTagDao;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 通过共用库维护商城隔离的人群标签登记。 */
@Repository
public class MallAudienceTagRepositoryAdapter implements MallAudienceTagRepository {
    private static final int TAG_QUERY_BATCH_SIZE = 100;
    private final MallAudienceTagDao dao;

    public MallAudienceTagRepositoryAdapter(MallAudienceTagDao dao) {
        this.dao = dao;
    }

    @Override
    public Optional<MallAudienceTag> find(String mallId, String tagId) {
        return Optional.ofNullable(dao.find(mallId, tagId));
    }

    @Override
    public List<MallAudienceTag> findByTagIds(String mallId, List<String> tagIds) {
        var tags = new ArrayList<MallAudienceTag>();
        for (int start = 0; start < tagIds.size(); start += TAG_QUERY_BATCH_SIZE) {
            int end = Math.min(start + TAG_QUERY_BATCH_SIZE, tagIds.size());
            tags.addAll(dao.findByTagIds(mallId, tagIds.subList(start, end)));
        }
        return tags;
    }

    @Override
    public List<MallAudienceTag> page(String mallId, String keyword, long afterId, int limit, Scope scope) {
        boolean searchTagId = keyword != null && keyword.chars().allMatch(character -> character < 128);
        return dao.page(mallId, keyword, afterId, limit, scope != Scope.ALL, scope == Scope.SHOP, searchTagId);
    }

    @Override
    public MallAudienceTag insert(String mallId, String tagId, String tagName, boolean enabled, boolean availableToShops) {
        try {
            dao.insert(mallId, tagId, tagName, enabled, availableToShops);
        } catch (DuplicateKeyException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "该标签 ID 已登记");
        }
        return find(mallId, tagId).orElseThrow(() -> new IllegalStateException("新增商城标签未写入"));
    }

    @Override
    public MallAudienceTag update(String mallId, String tagId, String tagName, boolean enabled, boolean availableToShops) {
        dao.update(mallId, tagId, tagName, enabled, availableToShops);
        return find(mallId, tagId)
                .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.NOT_FOUND, "商城标签不存在"));
    }
}
