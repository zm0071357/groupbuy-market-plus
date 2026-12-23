package groupbuy.ops.domain.mall.catalog.model.valobj;

import java.util.List;

/** 商城登记的外部标签标识及活动可选范围。 */
public record MallAudienceTag(long id, String tagId, String tagName, boolean enabled, boolean availableToShops) {
    /** 标签目录的读取范围。 */
    public enum Scope { ALL, MALL, SHOP }

    /** 以记录 ID 为位置的查询结果。 */
    public record Page(List<MallAudienceTag> items, String nextCursor) {
        public Page {
            items = List.copyOf(items);
        }
    }
}
