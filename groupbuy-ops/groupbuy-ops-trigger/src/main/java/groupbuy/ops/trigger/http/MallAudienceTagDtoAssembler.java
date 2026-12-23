package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Page;
import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Tag;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

/** 将商城标签结果转换为接口协议并关闭缓存。 */
final class MallAudienceTagDtoAssembler {
    private MallAudienceTagDtoAssembler() {}

    static Tag tag(MallAudienceTag tag) {
        return new Tag(tag.tagId(), tag.tagName(), tag.enabled(), tag.availableToShops());
    }

    static ResponseEntity<Response<Page>> page(MallAudienceTag.Page page) {
        return response(new Page(page.items().stream().map(MallAudienceTagDtoAssembler::tag).toList(), page.nextCursor()));
    }

    static <T> ResponseEntity<Response<T>> response(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(value));
    }
}
