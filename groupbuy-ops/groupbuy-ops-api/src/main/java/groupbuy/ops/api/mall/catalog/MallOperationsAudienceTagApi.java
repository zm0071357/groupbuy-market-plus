package groupbuy.ops.api.mall.catalog;

import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Create;
import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Page;
import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Tag;
import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Update;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/** 商城运营工作台查询及管理本商城的人群标签。 */
public interface MallOperationsAudienceTagApi {
    String PATH = "/workspace/api/v1/mall/audience-tags";

    /** 查询本商城人群标签。活动选择器默认仅查询启用标签。 */
    @GetMapping(PATH)
    ResponseEntity<Response<Page>> list(@RequestParam(value = "keyword", required = false) String keyword,
                                        @RequestParam(value = "cursor", required = false) String cursor,
                                        @RequestParam(value = "limit", defaultValue = "20") int limit,
                                        @RequestParam(value = "includeDisabled", defaultValue = "false") boolean includeDisabled);

    /** 为本商城登记一个标签。 */
    @PostMapping(PATH)
    ResponseEntity<Response<Tag>> create(@Valid @RequestBody Create request);

    /** 编辑本商城已有的标签，保留登记时的标签 ID。 */
    @PutMapping(PATH + "/{tagId}")
    ResponseEntity<Response<Tag>> edit(@PathVariable("tagId") String tagId, @Valid @RequestBody Update request);
}
