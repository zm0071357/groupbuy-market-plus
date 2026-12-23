package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.OperationsWorkbenchDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.valobj.ShopWorkspaceVO;
import groupbuy.market.plus.domain.trade.model.valobj.OperationsWorkbenchVO;
import groupbuy.market.plus.domain.trade.service.OperationsWorkbenchQueryService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;

/** 供可信运营服务按已经核验的商城与店铺归属查询交易。 */
@Slf4j
@RestController
@RequestMapping("/internal/ops/v1/operations/{mallId}")
public class OperationsWorkbenchController {
    private final OperationsWorkbenchQueryService query;

    public OperationsWorkbenchController(OperationsWorkbenchQueryService query) {
        this.query = query;
    }

    /** 分页查订单，商城单号查单保留商城和可选店铺边界。 */
    @GetMapping("/orders")
    public ResponseEntity<Response<OperationsWorkbenchDTO.Page<OperationsWorkbenchDTO.Order>>> orders(
            @PathVariable("mallId") String mallId,
            @RequestParam(name = "merchantId", required = false) String merchantId,
            @RequestParam(name = "activityId", required = false) Long activityId,
            @RequestParam(name = "teamId", required = false) String teamId,
            @RequestParam(name = "outTradeNo", required = false) String outTradeNo,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "to", required = false) Instant to,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        var result = query.orders(mallId, merchantId, activityId, teamId, outTradeNo, status, from, to,
                new ShopWorkspaceVO.PageRequest(page, size));
        return success(mapPage(result, OperationsWorkbenchController::order));
    }

    /** 按开团时间分页查询归属范围内的组队。 */
    @GetMapping("/teams")
    public ResponseEntity<Response<OperationsWorkbenchDTO.Page<OperationsWorkbenchDTO.Team>>> teams(
            @PathVariable("mallId") String mallId,
            @RequestParam(name = "merchantId", required = false) String merchantId,
            @RequestParam(name = "activityId", required = false) Long activityId,
            @RequestParam(name = "teamId", required = false) String teamId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "to", required = false) Instant to,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        var result = query.teams(mallId, merchantId, activityId, teamId, status, from, to,
                new ShopWorkspaceVO.PageRequest(page, size));
        return success(mapPage(result, OperationsWorkbenchController::team));
    }

    /** 汇总商城或选定店铺的全部组队，沿用组队查询的时间范围。 */
    @GetMapping("/team-statistics")
    public ResponseEntity<Response<OperationsWorkbenchDTO.TeamStatistics>> teamStatistics(
            @PathVariable("mallId") String mallId,
            @RequestParam(name = "merchantId", required = false) String merchantId,
            @RequestParam(name = "activityId", required = false) Long activityId,
            @RequestParam(name = "teamId", required = false) String teamId,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "to", required = false) Instant to) {
        var results = query.teamStatistics(mallId, merchantId, activityId, teamId, from, to);
        return success(new OperationsWorkbenchDTO.TeamStatistics(
                results.totalTeams(), results.completedTeams(), results.virtualCompletedTeams()));
    }

    /** 批量查询当前页店铺的在售活动和有效组队数量。 */
    @PostMapping("/shop-counts")
    public ResponseEntity<Response<List<OperationsWorkbenchDTO.ShopCounts>>> shopCounts(
            @PathVariable("mallId") String mallId, @RequestBody List<String> merchantIds) {
        return success(query.shopCounts(mallId, merchantIds).stream().map(row ->
                new OperationsWorkbenchDTO.ShopCounts(row.merchantId(), row.activeActivities(), row.activeTeams())).toList());
    }

    /** 返回可公开的参数错误，其他异常按查询暂不可用处理。 */
    @ExceptionHandler(AppException.class)
    public ResponseEntity<Response<Void>> businessError(AppException failure) {
        if ("SHOP_SSO_INVALID_REQUEST".equals(failure.getCode())
                || ResponseCodeEnum.ILLEGAL_PARAMETER.getCode().equals(failure.getCode())) {
            return invalid();
        }
        return unavailable(failure);
    }

    /** 缺失或无法解析的字段使用相同错误契约。 */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<Response<Void>> invalid() {
        return error(400, "SHOP_SSO_INVALID_REQUEST", "请核对工作台查询参数");
    }

    /** 查询失败时隐藏内部故障细节。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<Void>> unavailable(Exception failure) {
        log.warn("运营工作台交易查询失败", failure);
        return error(503, "SHOP_WORKSPACE_UNAVAILABLE", "拼团工作台暂不可用，请稍后重试");
    }

    private static OperationsWorkbenchDTO.Order order(OperationsWorkbenchVO.Order row) {
        return new OperationsWorkbenchDTO.Order(row.outTradeNo(), row.merchantId(), Long.toString(row.activityId()),
                row.activityName(), row.teamId(), row.payPrice(), iso(row.lockedAt()), row.status().name(),
                row.teamStatus() == null ? null : row.teamStatus().name());
    }

    private static OperationsWorkbenchDTO.Team team(OperationsWorkbenchVO.Team row) {
        return new OperationsWorkbenchDTO.Team(row.teamId(), row.merchantId(), Long.toString(row.activityId()),
                row.activityName(), row.status().name(), row.targetCount(), row.completeCount(),
                iso(row.startedAt()), iso(row.endTime()), row.virtualCompleted(), row.virtualCompletedCount());
    }

    private static String iso(Instant time) {
        return time == null ? null : time.toString();
    }

    private static <T, R> OperationsWorkbenchDTO.Page<R> mapPage(ShopWorkspaceVO.Page<T> page, Function<T, R> map) {
        return new OperationsWorkbenchDTO.Page<>(page.items().stream().map(map).toList(),
                page.page(), page.size(), page.hasMore());
    }

    private static <T> ResponseEntity<Response<T>> success(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.<T>builder().code("0000").info("成功").data(body).build());
    }

    private static ResponseEntity<Response<Void>> error(int status, String code, String info) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(Response.<Void>builder().code(code).info(info).build());
    }
}
