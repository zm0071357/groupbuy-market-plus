package groupbuy.market.plus.infrastructure.adapter.repository;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityAudienceRuleVO;
import groupbuy.market.plus.infrastructure.dao.po.Activity;

import java.util.Arrays;
import java.util.List;

/** 将活动表中的商城标签规则映射到领域，兼容历史单标签列。 */
final class ActivityAudienceRuleMapper {
    private ActivityAudienceRuleMapper() {
    }

    static ActivityAudienceRuleVO read(Activity activity) {
        String ids = activity.getRequiredAudienceTagIds();
        List<String> selected = ids == null ? null : ids.isEmpty() ? List.of() : Arrays.asList(ids.split(",", -1));
        return ActivityAudienceRuleVO.resolve(activity.getRequiredAudienceTagId(), selected, activity.getAudienceTagMatchMode());
    }
}
