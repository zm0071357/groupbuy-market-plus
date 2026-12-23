package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.CampaignProductDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.service.admin.CampaignProductService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import javax.annotation.Resource;
import java.util.List;

/** 通过核心运营凭证校验、发布或关闭一条商品报名。 */
@RestController
@RequestMapping("/admin/group-buy/campaign-products")
public class CampaignProductAdminController {

    @Resource
    private CampaignProductService service;

    /** 校验报名归属、报价和活动期间的冲突。 */
    @PostMapping("/{submissionId}/preview")
    public Response<Void> preview(@PathVariable long submissionId, @RequestBody CampaignProductDTO.Product product) {
        if (extended(product)) {
            service.preview(submissionId, owner(product), draft(product), offer(product));
        } else {
            service.preview(submissionId, owner(product), draft(product));
        }
        return success(null);
    }

    /** 首次发布生成拼团配置，同一条已发布报名重试时返回原活动编号。 */
    @PutMapping("/{submissionId}")
    public Response<CampaignProductDTO.Published> publish(@PathVariable long submissionId,
                                                          @RequestBody CampaignProductDTO.Product product) {
        long activityId = extended(product)
                ? service.publish(submissionId, owner(product), draft(product), offer(product))
                : service.publish(submissionId, owner(product), draft(product));
        return success(new CampaignProductDTO.Published(activityId));
    }

    /** 停止报名对应活动的新开团，未发布的报名也会阻止以后发布。 */
    @PostMapping("/{submissionId}/offline")
    public Response<Void> offline(@PathVariable long submissionId,
                                   @RequestParam(defaultValue = "false") boolean platformTakedown) {
        if (platformTakedown) {
            service.platformTakedown(submissionId);
        } else {
            service.offline(submissionId);
        }
        return success(null);
    }

    /** 沿用管理接口业务错误结构。 */
    @ExceptionHandler(AppException.class)
    public Response<Void> businessError(AppException exception) {
        return Response.<Void>builder().code(exception.getCode()).info(exception.getInfo()).build();
    }

    /** 将路径参数和请求体解析错误映射为参数错误。 */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public Response<Void> malformedRequest() {
        return Response.<Void>builder().code(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode())
                .info(ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo()).build();
    }

    /** 只返回当前归属下的外部商品编号、名称和现价。 */
    @GetMapping("/catalog")
    public Response<List<CampaignProductDTO.CatalogProduct>> catalog(@RequestParam String mallId,
            @RequestParam String merchantId, @RequestParam(defaultValue = "0") long afterId,
            @RequestParam(defaultValue = "20") int limit) {
        return success(service.catalog(ActivityOwnerVO.merchant(mallId, merchantId), afterId, limit).stream()
                .map(product -> new CampaignProductDTO.CatalogProduct(product.id(), product.goodsId(),
                        product.name(), product.originalPrice())).toList());
    }

    private boolean extended(CampaignProductDTO.Product product) {
        return product.playType() != null || product.tiers() != null
                || product.customerNewDays() != null || product.customerMaxCompletedOrders() != null;
    }

    private CampaignProductOfferVO offer(CampaignProductDTO.Product product) {
        var type = product.playType() == null ? null
                : CampaignProductOfferVO.PlayType.valueOf(product.playType().name());
        var tiers = product.tiers() == null ? null : product.tiers().stream()
                .map(tier -> tier == null ? null : new CampaignProductOfferVO.Tier(tier.targetCount(),
                        tier.strategy(), tier.value(), tier.threshold(), tier.minimumRealPaidCount())).toList();
        return new CampaignProductOfferVO(type, tiers, ActivityDraftVO.resolveCustomerRule(
                type == CampaignProductOfferVO.PlayType.OLD_BRINGS_NEW,
                product.customerNewDays(), product.customerMaxCompletedOrders()), product.requiredAudienceTagId(),
                product.requiredAudienceTagIds(), product.audienceTagMatchMode());
    }

    private ActivityOwnerVO owner(CampaignProductDTO.Product product) {
        return ActivityOwnerVO.merchant(product.mallId(), product.merchantId());
    }

    private ActivityDraftVO draft(CampaignProductDTO.Product product) {
        return new ActivityDraftVO(product.name(), product.goodsId(), ActivityOwnerVO.OPEN_SOURCE,
                ActivityOwnerVO.OPEN_CHANNEL, product.startTime(), product.endTime(), product.validMinutes(), 1,
                extended(product) ? List.of() : List.of(new GroupBuyTierVO(1L, product.targetCount(), product.memberPrice())),
                false, null, null, null, product.requiredAudienceTagId(),
                product.requiredAudienceTagIds(), product.audienceTagMatchMode());
    }

    private <T> Response<T> success(T data) {
        return Response.<T>builder().code(ResponseCodeEnum.SUCCESS.getCode()).info(ResponseCodeEnum.SUCCESS.getInfo())
                .data(data).build();
    }
}
