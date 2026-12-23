package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.MallAudienceTagDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.mall.adapter.port.MallAudienceTagQueryPort;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static groupbuy.market.plus.trigger.http.MallAccessAuthConfig.MALL_ID_ATTRIBUTE;

/** 商城服务端查询自己的已登记人群标签。 */
@RestController
public class MallAudienceTagQueryController {
    private final MallAudienceTagQueryPort tags;

    public MallAudienceTagQueryController(MallAudienceTagQueryPort tags) {
        this.tags = tags;
    }

    /** 以鉴权后的商城为范围，根据查询条件返回一页标签。 */
    @GetMapping("/open/v1/group-buy/audience-tags")
    public ResponseEntity<Response<MallAudienceTagDTO.Page>> list(
            @RequestAttribute(MALL_ID_ATTRIBUTE) String mallId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") String limit) {
        String search = keyword == null ? null : keyword.strip();
        if (search != null && (search.codePointCount(0, search.length()) > 128
                || search.codePoints().anyMatch(Character::isISOControl))
                || cursor != null && !validCursor(cursor) || !limit.matches("[1-9][0-9]?|100")) {
            return response(HttpStatus.BAD_REQUEST, ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(),
                    ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo(), null);
        }
        var result = tags.find(mallId, search, cursor, Integer.parseInt(limit));
        if (result.isEmpty()) {
            return response(HttpStatus.SERVICE_UNAVAILABLE, "MALL_AUDIENCE_TAGS_UNAVAILABLE",
                    "暂时无法查询商城人群标签，请稍后重试", null);
        }
        var page = result.get();
        var items = page.items().stream()
                .map(tag -> new MallAudienceTagDTO.Tag(tag.tagId(), tag.tagName(), tag.enabled(), tag.availableToShops()))
                .toList();
        return response(HttpStatus.OK, ResponseCodeEnum.SUCCESS.getCode(), ResponseCodeEnum.SUCCESS.getInfo(),
                new MallAudienceTagDTO.Page(items, page.nextCursor()));
    }

    private static boolean validCursor(String cursor) {
        if (!cursor.matches("[0-9]{1,19}")) {
            return false;
        }
        try {
            Long.parseLong(cursor);
            return true;
        } catch (NumberFormatException failure) {
            return false;
        }
    }

    private static ResponseEntity<Response<MallAudienceTagDTO.Page>> response(
            HttpStatus status, String code, String info, MallAudienceTagDTO.Page page) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(Response.<MallAudienceTagDTO.Page>builder().code(code).info(info).data(page).build());
    }
}
