package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.MallNotifyTaskResponseDTO;
import groupbuy.market.plus.api.dto.MallRefundResultRequestDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

/** 商城退款结果回传和运营通知任务查询。 */
@RestController
public class MallTradeNotificationController {

    @Resource
    private MallTradeNotificationService service;

    @Resource
    private MallAccessService mallAccessService;

    /** 商城执行退款后提交成功或失败结果。 */
    @PostMapping("/trade/refund_result")
    public Response<Void> reportRefundResult(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                             @RequestBody MallRefundResultRequestDTO request) {
        service.reportRefundResult(ActivityOwnerVO.merchant(mallId, request.merchantId()), request.outTradeNo(),
                request.refundRequestId(), request.status(), request.outRefundNo(), request.completedAt());
        return success(null);
    }

    /** 运营按商城查看通知状态和退款状态。 */
    @GetMapping("/admin/group-buy/malls/{mallId}/notify-tasks")
    public Response<List<MallNotifyTaskResponseDTO>> list(@PathVariable("mallId") String mallId,
                                                          @RequestParam(value = "afterId", defaultValue = "0") long afterId,
                                                          @RequestParam(value = "limit", defaultValue = "20") int limit,
                                                          @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                                          @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        requireMallInScope(mallId, scope, ownerAccountId);
        return success(service.listForMall(mallId, afterId, limit).stream().map(task ->
                new MallNotifyTaskResponseDTO(task.id(), task.eventId(), task.merchantId(), task.teamId(),
                        task.outTradeNo(), task.type().name(), task.notifyStatus(), task.notifyCount(), task.refundStatus()))
                .toList());
    }

    /** 将指定商城已失败的通知重新放入投递队列。 */
    @PostMapping("/admin/group-buy/malls/{mallId}/notify-tasks/{eventId}/retry")
    public Response<Void> retry(@PathVariable("mallId") String mallId, @PathVariable("eventId") String eventId,
                                @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        requireMallInScope(mallId, scope, ownerAccountId);
        service.retry(mallId, eventId);
        return success(null);
    }

    private void requireMallInScope(String mallId, String scope, Long ownerAccountId) {
        if (mallAccessService.find(OpsMallScope.parse(scope), ownerAccountId, mallId) == null) {
            ResponseCodeEnum code = ResponseCodeEnum.E0013;
            throw new AppException(code.getCode(), code.getInfo());
        }
    }

    /** 按统一结构返回业务拒绝。 */
    @ExceptionHandler(AppException.class)
    public Response<Void> businessError(AppException exception) {
        return Response.<Void>builder().code(exception.getCode()).info(exception.getInfo()).build();
    }

    private <T> Response<T> success(T data) {
        return Response.<T>builder().code(ResponseCodeEnum.SUCCESS.getCode()).info(ResponseCodeEnum.SUCCESS.getInfo())
                .data(data).build();
    }
}
