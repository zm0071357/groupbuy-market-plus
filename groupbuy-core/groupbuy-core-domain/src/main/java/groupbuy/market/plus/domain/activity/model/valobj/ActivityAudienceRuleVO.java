package groupbuy.market.plus.domain.activity.model.valobj;

import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;

import java.util.List;
import java.util.regex.Pattern;

/** 活动限定的标签集合，以及用户须命中任一标签或全部标签的规则。 */
public record ActivityAudienceRuleVO(List<String> tagIds, String matchMode) {
    public static final String ANY = "ANY";
    public static final String ALL = "ALL";

    private static final Pattern TAG_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}");

    /** 标签按 ID 排序去重，保证相同集合生成同一份活动快照。 */
    public ActivityAudienceRuleVO {
        if (matchMode != null && !ANY.equals(matchMode) && !ALL.equals(matchMode)) {
            throw invalid("人群标签匹配方式无效");
        }
        for (String tagId : tagIds) {
            if (tagId == null || !TAG_ID.matcher(tagId).matches()) {
                throw invalid("人群标签 ID 格式无效");
            }
        }
        tagIds = tagIds.stream().distinct().sorted().toList();
        matchMode = tagIds.size() > 1 && ALL.equals(matchMode) ? ALL : ANY;
    }

    /** 集合未提供时读取历史单标签，显式空集合表示不限人群。 */
    public static ActivityAudienceRuleVO resolve(String legacyTagId, List<String> tagIds, String matchMode) {
        List<String> selected = tagIds == null ? legacyTags(legacyTagId) : tagIds;
        return new ActivityAudienceRuleVO(selected, matchMode);
    }

    /** 单标签规则序列化时保留历史字段供已有发布方读取。 */
    public String singleTagId() {
        return tagIds.size() == 1 ? tagIds.get(0) : null;
    }

    private static List<String> legacyTags(String legacyTagId) {
        return legacyTagId == null ? List.of() : List.of(legacyTagId);
    }

    private static AppException invalid(String info) {
        return new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), info);
    }
}
