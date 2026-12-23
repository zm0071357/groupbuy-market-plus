package groupbuy.market.plus.api.dto;

import java.util.List;

/** 商城人群标签开放查询的返回数据。 */
public final class MallAudienceTagDTO {
    private MallAudienceTagDTO() {
    }

    /** 已在团一团登记的商城标签及开放状态。 */
    public record Tag(String tagId, String tagName, boolean enabled, boolean availableToShops) {}

    /** 一页商城标签。到达末页时游标为空。 */
    public record Page(List<Tag> items, String nextCursor) {}
}
