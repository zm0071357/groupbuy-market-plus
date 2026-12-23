package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 按商城归属读取及更新标签记录。 */
public interface MallAudienceTagDao {
    /** 读取单条商城标签。 */
    MallAudienceTag find(@Param("mallId") String mallId, @Param("tagId") String tagId);

    /** 查询单批商城标签记录。 */
    List<MallAudienceTag> findByTagIds(@Param("mallId") String mallId, @Param("tagIds") List<String> tagIds);

    /** 按记录 ID 升序分页，限制可选状态及搜索范围。 */
    List<MallAudienceTag> page(@Param("mallId") String mallId, @Param("keyword") String keyword,
                              @Param("afterId") long afterId, @Param("limit") int limit,
                              @Param("activeOnly") boolean activeOnly, @Param("shopOnly") boolean shopOnly,
                              @Param("searchTagId") boolean searchTagId);

    /** 创建商城标签记录。 */
    int insert(@Param("mallId") String mallId, @Param("tagId") String tagId, @Param("tagName") String tagName,
               @Param("enabled") boolean enabled, @Param("availableToShops") boolean availableToShops);

    /** 按固定外部标签 ID 更新名称及范围。 */
    int update(@Param("mallId") String mallId, @Param("tagId") String tagId, @Param("tagName") String tagName,
               @Param("enabled") boolean enabled, @Param("availableToShops") boolean availableToShops);
}
