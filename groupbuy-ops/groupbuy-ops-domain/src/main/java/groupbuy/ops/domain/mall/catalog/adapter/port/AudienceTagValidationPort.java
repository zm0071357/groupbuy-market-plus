package groupbuy.ops.domain.mall.catalog.adapter.port;

import java.util.List;

/** 检查活动人群标签对当前商城及店铺是否可用。 */
public interface AudienceTagValidationPort {
    /** 校验全部所选标签。空集合表示不限人群。发布时还须确认标签启用及可选范围。 */
    void validate(String mallId, List<String> tagIds, boolean shop, boolean publishing);
}
