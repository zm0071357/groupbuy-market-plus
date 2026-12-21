package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.MallActivityAdminDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.entity.ManagedActivityEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyPrice;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.service.admin.ActivityAdminService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

/** 提供商城服务端选品同步、普通团配置和发布接口。 */
@RestController
@RequestMapping({"/open/v1/group-buy/shop", "/open/v1/group-buy/merchants/{merchantId}"})
public class MallActivityAdminController {

    private static final int DEFAULT_VALID_MINUTES = 30;
    private static final int DEFAULT_USER_LIMIT = 1;

    @Resource
    private ActivityAdminService service;

    /** 新增或同步该商家名下商城商品。 */
    @PutMapping("/products/{goodsId}")
    public Response<Void> syncProduct(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                      @PathVariable(value = "merchantId", required = false) String pathMerchantId,
                                      @RequestParam(value = "merchantId", required = false) String merchantId, @PathVariable String goodsId,
                                      @RequestBody MallActivityAdminDTO.ProductRequest request) {
        service.syncProduct(owner(mallId, pathMerchantId, merchantId), goodsId, request.name(),
                request.originalPrice(), request.enabled());
        return success(null);
    }

    /** 按主键游标查询该商家已同步商品。 */
    @GetMapping("/products")
    public Response<List<MallActivityAdminDTO.Product>> products(
            @RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
            @PathVariable(value = "merchantId", required = false) String pathMerchantId,
            @RequestParam(value = "merchantId", required = false) String merchantId, @RequestParam(defaultValue = "0") long afterId,
            @RequestParam(defaultValue = "20") int limit) {
        return success(service.products(owner(mallId, pathMerchantId, merchantId), afterId, limit).stream()
                .map(row -> new MallActivityAdminDTO.Product(row.id(), row.goodsId(), row.name(), row.originalPrice())).toList());
    }

    /** 按主键游标查询该商家活动。 */
    @GetMapping("/activities")
    public Response<List<MallActivityAdminDTO.Activity>> list(
            @RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
            @PathVariable(value = "merchantId", required = false) String pathMerchantId,
            @RequestParam(value = "merchantId", required = false) String merchantId, @RequestParam(defaultValue = "0") long afterId,
            @RequestParam(defaultValue = "20") int limit) {
        return success(service.list(owner(mallId, pathMerchantId, merchantId), afterId, limit).stream()
                .map(this::toDto).toList());
    }

    /** 查询该商家的活动配置与状态。 */
    @GetMapping("/activities/{id}")
    public Response<MallActivityAdminDTO.Activity> detail(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                                         @PathVariable(value = "merchantId", required = false) String pathMerchantId,
                                                         @RequestParam(value = "merchantId", required = false) String merchantId, @PathVariable long id) {
        return success(toDto(service.detail(owner(mallId, pathMerchantId, merchantId), id)));
    }

    /** 校验草稿并返回预览价。 */
    @PostMapping("/activities/preview")
    public Response<MallActivityAdminDTO.Preview> preview(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                                         @PathVariable(value = "merchantId", required = false) String pathMerchantId,
                                                         @RequestParam(value = "merchantId", required = false) String merchantId,
                                                         @RequestBody MallActivityAdminDTO.Draft draft) {
        ActivityDraftVO validated = service.preview(owner(mallId, pathMerchantId, merchantId), toDomain(draft));
        return success(new MallActivityAdminDTO.Preview(toDto(validated), GroupBuyPrice.leaderPrice(validated.tiers().get(0).memberPrice())));
    }

    /** 为指定商家创建活动草稿。 */
    @PostMapping("/activities")
    public Response<MallActivityAdminDTO.Id> create(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                                    @PathVariable(value = "merchantId", required = false) String pathMerchantId,
                                                    @RequestParam(value = "merchantId", required = false) String merchantId,
                                                    @RequestBody MallActivityAdminDTO.Draft draft) {
        return success(new MallActivityAdminDTO.Id(service.create(owner(mallId, pathMerchantId, merchantId), toDomain(draft))));
    }

    /** 更新指定商家尚未发布的活动草稿。 */
    @PutMapping("/activities/{id}")
    public Response<Void> update(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                 @PathVariable(value = "merchantId", required = false) String pathMerchantId,
                                 @RequestParam(value = "merchantId", required = false) String merchantId, @PathVariable long id,
                                 @RequestBody MallActivityAdminDTO.Draft draft) {
        service.update(owner(mallId, pathMerchantId, merchantId), id, toDomain(draft));
        return success(null);
    }

    /** 发布指定商家活动并返回活动编号。 */
    @PostMapping("/activities/{id}/publish")
    public Response<MallActivityAdminDTO.Id> publish(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                                     @PathVariable(value = "merchantId", required = false) String pathMerchantId,
                                                     @RequestParam(value = "merchantId", required = false) String merchantId, @PathVariable long id) {
        return success(new MallActivityAdminDTO.Id(service.publish(owner(mallId, pathMerchantId, merchantId), id)));
    }

    /** 下架指定商家活动，已有组队继续处理。 */
    @PostMapping("/activities/{id}/offline")
    public Response<Void> offline(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                  @PathVariable(value = "merchantId", required = false) String pathMerchantId,
                                  @RequestParam(value = "merchantId", required = false) String merchantId, @PathVariable long id) {
        service.offline(owner(mallId, pathMerchantId, merchantId), id);
        return success(null);
    }

    /** 映射活动业务错误。 */
    @ExceptionHandler(AppException.class)
    public Response<Void> businessError(AppException exception) {
        return Response.<Void>builder().code(exception.getCode()).info(exception.getInfo()).build();
    }

    private ActivityOwnerVO owner(String mallId, String pathMerchantId, String merchantId) {
        if (pathMerchantId != null && merchantId != null && !pathMerchantId.equals(merchantId)) {
            throw new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo());
        }
        return ActivityOwnerVO.merchant(mallId, pathMerchantId == null ? merchantId : pathMerchantId);
    }

    private ActivityDraftVO toDomain(MallActivityAdminDTO.Draft draft) {
        int validMinutes = draft.validMinutes() == null ? DEFAULT_VALID_MINUTES : draft.validMinutes();
        int userLimit = draft.userLimit() == null ? DEFAULT_USER_LIMIT : draft.userLimit();
        return new ActivityDraftVO(draft.name(), draft.goodsId(), ActivityOwnerVO.OPEN_SOURCE, ActivityOwnerVO.OPEN_CHANNEL,
                draft.startTime(), draft.endTime(), validMinutes, userLimit,
                List.of(new GroupBuyTierVO(1L, draft.targetCount(), draft.memberPrice())), false, null, null);
    }

    private MallActivityAdminDTO.Activity toDto(ManagedActivityEntity activity) {
        return new MallActivityAdminDTO.Activity(activity.id(), activity.activityId(), activity.state().name(), toDto(activity.draft()));
    }

    private MallActivityAdminDTO.Draft toDto(ActivityDraftVO draft) {
        GroupBuyTierVO tier = draft.tiers().get(0);
        return new MallActivityAdminDTO.Draft(draft.name(), draft.goodsId(), draft.startTime(), draft.endTime(),
                tier.targetCount(), tier.memberPrice(), draft.validMinutes(), draft.userLimit());
    }

    private <T> Response<T> success(T data) {
        return Response.<T>builder().code(ResponseCodeEnum.SUCCESS.getCode()).info(ResponseCodeEnum.SUCCESS.getInfo())
                .data(data).build();
    }
}
