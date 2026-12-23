package groupbuy.ops.api.mall.catalog;

import groupbuy.ops.api.response.Response;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 供已认证的拼团核心读取当前商城登记的标签。 */
@RequestMapping(InternalMallAudienceTagApi.BASE)
public interface InternalMallAudienceTagApi {
    String BASE = "/internal/merchant/v1/shop-intake/audience-tags";

    /** 读取可信商城归属下的全部标签，包括停用标签。 */
    @GetMapping
    ResponseEntity<Response<MallAudienceTagDTO.Page>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "limit", defaultValue = "20") int limit);
}
