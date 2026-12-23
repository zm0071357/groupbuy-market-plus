package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.ShopDailyActivityDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopDailyOfferVO;
import groupbuy.market.plus.domain.activity.service.admin.ActivityAdminService;
import groupbuy.market.plus.domain.activity.service.admin.ShopDailyActivityService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;

/** 使用核心管理凭证执行店铺日常活动和已批准固定价的大促活动。 */
@Slf4j
@RestController
@RequestMapping("/internal/ops/v1")
public class ShopDailyActivityController {
    private static final String DAILY_ID_PATH = "/shop-daily/{dailyId}";
    private static final String CAMPAIGN_ID_PATH = "/shop-campaign/{publicationId}";
    private final ShopDailyActivityService service;
    private final ActivityAdminService activityAdmin;

    public ShopDailyActivityController(ShopDailyActivityService service, ActivityAdminService activityAdmin) {
        this.service = service;
        this.activityAdmin = activityAdmin;
    }

    /** 生效活动并返回核心编号，重试使用同一份已保存的报价。 */
    @PutMapping(DAILY_ID_PATH)
    public ResponseEntity<Response<ShopDailyActivityDTO.Published>> publish(@PathVariable("dailyId") String dailyId,
            @RequestBody ShopDailyActivityDTO.Publication publication) {
        long id = service.publish(dailyId, ActivityOwnerVO.merchant(publication.mallId(), publication.merchantId()),
                toOffer(publication));
        return success(new ShopDailyActivityDTO.Published(Long.toString(id)));
    }

    /** 开场执行最终批准的活动报价和排期。 */
    @PutMapping(CAMPAIGN_ID_PATH)
    public ResponseEntity<Response<ShopDailyActivityDTO.Published>> publishCampaign(
            @PathVariable("publicationId") String publicationId,
            @RequestBody ShopDailyActivityDTO.Publication publication) {
        long id = service.publishCampaign(publicationId, ActivityOwnerVO.merchant(publication.mallId(), publication.merchantId()),
                toOffer(publication));
        return success(new ShopDailyActivityDTO.Published(Long.toString(id)));
    }

    private static ShopDailyOfferVO toOffer(ShopDailyActivityDTO.Publication publication) {
        var tiers = publication.tiers() == null ? null : publication.tiers().stream()
                .map(tier -> tier == null ? null
                        : new ShopDailyOfferVO.Tier(tier.targetCount(), tier.memberPrice(), tier.leaderPrice(),
                                tier.minimumRealPaidCount())).toList();
        return new ShopDailyOfferVO(publication.skuId(), publication.goodsName(), publication.originalPrice(),
                publication.name(), publication.playType(), publication.startTime(), publication.endTime(),
                publication.validMinutes(), publication.userLimit(), tiers, publication.skipGroupPrice(),
                publication.customerNewDays(), publication.customerMaxCompletedOrders(), publication.requiredAudienceTagId(),
                publication.requiredAudienceTagIds(), publication.audienceTagMatchMode());
    }

    /** 查询已确认的核心编号，允许运营服务对账超时的写入。 */
    @GetMapping(DAILY_ID_PATH)
    public ResponseEntity<Response<ShopDailyActivityDTO.Published>> status(@PathVariable("dailyId") String dailyId,
            @RequestParam("mallId") String mallId, @RequestParam("merchantId") String merchantId) {
        long id = service.findActivityId(dailyId, ActivityOwnerVO.merchant(mallId, merchantId));
        return success(new ShopDailyActivityDTO.Published(Long.toString(id)));
    }

    /** 读取大促发布结果，重试时沿用原发布编号。 */
    @GetMapping(CAMPAIGN_ID_PATH)
    public ResponseEntity<Response<ShopDailyActivityDTO.Published>> campaignStatus(
            @PathVariable("publicationId") String publicationId,
            @RequestParam("mallId") String mallId, @RequestParam("merchantId") String merchantId) {
        long id = service.findCampaignActivityId(publicationId, ActivityOwnerVO.merchant(mallId, merchantId));
        return success(new ShopDailyActivityDTO.Published(Long.toString(id)));
    }

    /** 只读检查核心已经登记的同店同 SKU 排期。 */
    @GetMapping({"/shop-daily/conflict", "/shop-campaign/conflict"})
    public ResponseEntity<Response<ShopDailyActivityDTO.Conflict>> conflict(@RequestParam("mallId") String mallId,
            @RequestParam("merchantId") String merchantId, @RequestParam("skuId") String skuId,
            @RequestParam("startTime") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startTime,
            @RequestParam("endTime") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endTime) {
        var owner = ActivityOwnerVO.merchant(mallId, merchantId);
        return success(new ShopDailyActivityDTO.Conflict(service.hasSaleConflict(owner, skuId, startTime, endTime)));
    }

    /** 停止新开团和参团，保留已有订单支付补报。 */
    @PostMapping(DAILY_ID_PATH + "/end")
    public ResponseEntity<Response<Void>> end(@PathVariable("dailyId") String dailyId,
                                              @RequestBody ShopDailyActivityDTO.Owner owner,
                                              @RequestParam(defaultValue = "false") boolean platformTakedown) {
        ActivityOwnerVO scope = ActivityOwnerVO.merchant(owner.mallId(), owner.merchantId());
        if (platformTakedown) {
            service.platformTakedown(dailyId, scope, false);
        } else {
            service.end(dailyId, scope);
        }
        return success(null);
    }

    /** 下架指定店铺大促商品，已有订单走核心补报及关单。 */
    @PostMapping(CAMPAIGN_ID_PATH + "/end")
    public ResponseEntity<Response<Void>> endCampaign(@PathVariable("publicationId") String publicationId,
                                                       @RequestBody ShopDailyActivityDTO.Owner owner,
                                                       @RequestParam(defaultValue = "false") boolean platformTakedown) {
        ActivityOwnerVO scope = ActivityOwnerVO.merchant(owner.mallId(), owner.merchantId());
        if (platformTakedown) {
            service.platformTakedown(publicationId, scope, true);
        } else {
            service.endCampaign(publicationId, scope);
        }
        return success(null);
    }

    /** 关停商城直接发布的普通团，校验商城和店铺归属并保留既有组队的补报路径。 */
    @PostMapping("/direct-mall-activities/{activityId}/end")
    public ResponseEntity<Response<Void>> endDirectMallActivity(@PathVariable("activityId") long activityId,
                                                                 @RequestBody ShopDailyActivityDTO.Owner owner,
                                                                 @RequestParam(defaultValue = "false") boolean platformTakedown) {
        if (activityId <= 0) {
            return invalidRequest();
        }
        ActivityOwnerVO scope = ActivityOwnerVO.merchant(owner.mallId(), owner.merchantId());
        if (platformTakedown) {
            activityAdmin.platformTakedown(scope, activityId);
        } else {
            activityAdmin.offline(scope, activityId);
        }
        return success(null);
    }

    /** 将业务拒绝转换为运营服务可判定是否重试的状态码。 */
    @ExceptionHandler(AppException.class)
    public ResponseEntity<Response<Void>> businessError(AppException failure) {
        HttpStatus status = switch (failure.getCode()) {
            case "E0039" -> HttpStatus.NOT_FOUND;
            case "E0041", "E0042", "E0040" -> HttpStatus.CONFLICT;
            case "E0043" -> HttpStatus.FORBIDDEN;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(Response.<Void>builder().code(failure.getCode()).info(failure.getInfo()).build());
    }

    /** 请求体或路径格式错误沿用 0002。 */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<Response<Void>> invalidRequest() {
        var code = ResponseCodeEnum.ILLEGAL_PARAMETER;
        return businessError(new AppException(code.getCode(), code.getInfo()));
    }

    /** 未知异常可能发生在提交或回包时，由运营服务对账后重试。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<Void>> unavailable(Exception failure) {
        log.error("执行店铺固定价活动失败", failure);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                .body(Response.<Void>builder().code(ResponseCodeEnum.UN_ERROR.getCode())
                        .info("店铺日常活动服务暂时不可用").build());
    }

    private <T> ResponseEntity<Response<T>> success(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.<T>builder().code(ResponseCodeEnum.SUCCESS.getCode())
                        .info(ResponseCodeEnum.SUCCESS.getInfo()).data(data).build());
    }
}
