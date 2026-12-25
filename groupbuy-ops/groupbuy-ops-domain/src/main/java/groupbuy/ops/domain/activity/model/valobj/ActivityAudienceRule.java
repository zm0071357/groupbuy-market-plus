package groupbuy.ops.domain.activity.model.valobj;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;

import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** 日常和大促共用的活动参与人群规则。 */
public record ActivityAudienceRule(List<String> tagIds, String matchMode) {
    private static final Pattern TAG_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}");

    public ActivityAudienceRule {
        if (matchMode != null && !"ANY".equals(matchMode) && !"ALL".equals(matchMode)) {
            throw invalid("请选择满足任一标签或满足全部标签");
        }
        var sortedIds = new TreeSet<String>();
        for (String id : tagIds) {
            if (id == null || !TAG_ID.matcher(id).matches()) {
                throw invalid("人群标签 ID 格式无效");
            }
            sortedIds.add(id);
        }
        // 标签顺序和重复值不影响资格或已发布规则的比较。
        tagIds = List.copyOf(sortedIds);
        matchMode = tagIds.size() > 1 && "ALL".equals(matchMode) ? "ALL" : "ANY";
    }

    /** 显式传入空数组时清除标签，缺少数组时兼容旧单标签字段。 */
    public static ActivityAudienceRule of(String legacyTagId, List<String> tagIds, String matchMode) {
        var effective = tagIds != null ? tagIds : legacyTagId == null ? List.<String>of() : List.of(legacyTagId);
        return new ActivityAudienceRule(effective, matchMode);
    }

    /** 面向旧调用方提供单标签活动的标签 ID。 */
    public String singleTagId() {
        return tagIds.size() == 1 ? tagIds.get(0) : null;
    }

    private static MerchantException invalid(String message) {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, message);
    }
}
