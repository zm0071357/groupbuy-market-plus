package groupbuy.ops.domain.mall.catalog.adapter.repository;

import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;

import java.util.List;
import java.util.Optional;

/** 按可信商城归属读写该商城登记的人群标签。 */
public interface MallAudienceTagRepository {
    /** 根据外部标签标识查询本商城登记记录。 */
    Optional<MallAudienceTag> find(String mallId, String tagId);

    /** 查询本商城指定标签的登记记录，未登记的 ID 不返回。 */
    List<MallAudienceTag> findByTagIds(String mallId, List<String> tagIds);

    /** 按记录 ID 升序查询下一段数据。 */
    List<MallAudienceTag> page(String mallId, String keyword, long afterId, int limit, Scope scope);

    /** 登记标签，重复登记同一外部 ID 时拒绝写入。 */
    MallAudienceTag insert(String mallId, String tagId, String tagName, boolean enabled, boolean availableToShops);

    /** 修改标签名称及可选范围，外部标签标识保持稳定。 */
    MallAudienceTag update(String mallId, String tagId, String tagName, boolean enabled, boolean availableToShops);
}
