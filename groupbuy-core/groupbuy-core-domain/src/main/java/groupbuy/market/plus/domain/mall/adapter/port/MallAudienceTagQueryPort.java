package groupbuy.market.plus.domain.mall.adapter.port;

import java.util.List;
import java.util.Optional;

/** 按已认证的商城读取已登记的人群标签。 */
public interface MallAudienceTagQueryPort {
    /** 查询一页商城标签，依赖不可用时返回空。 */
    Optional<Page> find(String mallId, String keyword, String cursor, int limit);

    /** 已登记的标签定义及状态。 */
    record Tag(String tagId, String tagName, Boolean enabled, Boolean availableToShops) {}

    /** 标签列表及下一页游标。 */
    record Page(List<Tag> items, String nextCursor) {}
}
