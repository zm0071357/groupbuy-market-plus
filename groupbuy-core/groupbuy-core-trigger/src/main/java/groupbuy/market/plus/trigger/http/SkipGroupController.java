package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.SkipGroupDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.service.settle.SkipGroupService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

/** 免拼操作只接受认证商城的服务端请求。 */
@RestController
@RequestMapping("/trade/skip_group")
public class SkipGroupController {
    @Resource
    private SkipGroupService service;

    /** 用一次机会完成指定订单所在的原团。 */
    @PostMapping
    public Response<SkipGroupDTO.Result> complete(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                                   @RequestBody SkipGroupDTO.Request request) {
        String teamId = service.complete(ActivityOwnerVO.merchant(mallId, request.merchantId()),
                request.userId(), request.outTradeNo());
        return success(new SkipGroupDTO.Result(teamId, OrderStatusEnum.SETTLED.getCode()));
    }

    /** 商城查看用户的免拼次数。 */
    @GetMapping("/balance")
    public Response<SkipGroupDTO.Balance> balance(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                                  @RequestParam("userId") String userId) {
        var balance = service.balance(mallId, userId);
        return success(new SkipGroupDTO.Balance(balance.policy().enabled(), balance.policy().threshold(),
                balance.progress().available(), balance.progress().ordersUntilNext()));
    }

    /** 业务拒绝沿用交易接口响应结构。 */
    @ExceptionHandler(AppException.class)
    public Response<Void> businessError(AppException exception) {
        return Response.<Void>builder().code(exception.getCode()).info(exception.getInfo()).build();
    }

    private <T> Response<T> success(T data) {
        return Response.<T>builder().code(ResponseCodeEnum.SUCCESS.getCode())
                .info(ResponseCodeEnum.SUCCESS.getInfo()).data(data).build();
    }
}
