package groupbuy.ops.domain.mall.catalog.service;

import groupbuy.ops.domain.mall.catalog.adapter.port.AudienceTagValidationPort;
import groupbuy.ops.domain.mall.catalog.adapter.repository.MallAudienceTagRepository;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Page;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 管理商城人群标签目录及活动发布时的引用校验。 */
@Service
@MerchantFeatureComponent
public class MallAudienceTagService implements AudienceTagValidationPort {
    private static final Pattern TAG_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}");
    private static final Pattern CURSOR = Pattern.compile("[0-9]{1,19}");
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_TAG_NAME_LENGTH = 128;

    private final MallAudienceTagRepository repository;

    public MallAudienceTagService(MallAudienceTagRepository repository) {
        this.repository = repository;
    }

    /** 按指定归属及可选范围搜索标签。 */
    public Page list(String mallId, String keyword, String cursor, int limit, Scope scope) {
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw invalid("分页大小应为 1 至 100");
        }
        String search = keyword == null ? null : keyword.strip();
        if (search != null && (search.codePointCount(0, search.length()) > MAX_TAG_NAME_LENGTH
                || search.codePoints().anyMatch(Character::isISOControl))) {
            throw invalid("标签搜索词格式无效");
        }
        List<MallAudienceTag> rows = repository.page(mallId, search, afterId(cursor), limit + 1, scope);
        if (rows.size() <= limit) {
            return new Page(rows, null);
        }
        return new Page(rows.subList(0, limit), Long.toString(rows.get(limit - 1).id()));
    }

    /** 为当前商城登记一个标签。 */
    public MallAudienceTag create(String mallId, String tagId, String tagName, boolean enabled, boolean availableToShops) {
        requireTagId(tagId);
        return repository.insert(mallId, tagId, name(tagName), enabled, availableToShops);
    }

    /** 更新本商城标签名称和可选状态。 */
    public MallAudienceTag edit(String mallId, String tagId, String tagName, boolean enabled, boolean availableToShops) {
        requireTagId(tagId);
        return repository.update(mallId, tagId, name(tagName), enabled, availableToShops);
    }

    @Override
    public void validate(String mallId, List<String> tagIds, boolean shop, boolean publishing) {
        if (tagIds.isEmpty()) {
            return;
        }
        var selectedIds = tagIds.stream().distinct().toList();
        selectedIds.forEach(MallAudienceTagService::requireTagId);
        var tags = repository.findByTagIds(mallId, selectedIds).stream()
                .collect(Collectors.toMap(MallAudienceTag::tagId, Function.identity()));
        for (String tagId : selectedIds) {
            MallAudienceTag tag = tags.get(tagId);
            if (tag == null) {
                throw invalid("请选择本商城登记的人群标签");
            }
            if (publishing && (!tag.enabled() || shop && !tag.availableToShops())) {
                throw invalid("所选人群标签已不可用于发布活动，请重新选择");
            }
        }
    }

    private static long afterId(String cursor) {
        if (cursor == null || cursor.isEmpty()) {
            return 0;
        }
        if (CURSOR.matcher(cursor).matches()) {
            try {
                return Long.parseLong(cursor);
            } catch (NumberFormatException failure) {
                throw invalid("标签分页游标无效");
            }
        }
        throw invalid("标签分页游标无效");
    }

    private static void requireTagId(String tagId) {
        if (tagId == null || !TAG_ID.matcher(tagId).matches()) {
            throw invalid("标签 ID 格式无效");
        }
    }

    private static String name(String tagName) {
        String name = tagName == null ? "" : tagName.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > MAX_TAG_NAME_LENGTH
                || name.codePoints().anyMatch(Character::isISOControl)) {
            throw invalid("标签名称须为 1 至 128 个字符");
        }
        return name;
    }

    private static MerchantException invalid(String reason) {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, reason);
    }
}
