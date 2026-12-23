package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.ShopWorkspaceDTO;
import groupbuy.market.plus.api.dto.OperationsWorkbenchDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopWorkspaceVO;
import groupbuy.market.plus.domain.activity.service.admin.ShopWorkspaceQueryService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.function.Function;
import java.util.regex.Pattern;

/** 提供受后台服务凭证保护的单店工作区查询。 */
@Slf4j
@RestController
@RequestMapping("/internal/ops/v1/shop-workspace/malls/{mallId}/activities")
public class ShopWorkspaceQueryController {
    private static final Pattern TEAM_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private final ShopWorkspaceQueryService service;

    public ShopWorkspaceQueryController(ShopWorkspaceQueryService service) {
        this.service = service;
    }

    /** 分页展示指定店铺的活动。 */
    @GetMapping
    public ResponseEntity<Response<ShopWorkspaceDTO.Page<ShopWorkspaceDTO.Activity>>> activities(
            @PathVariable String mallId, @RequestParam("merchantId") String merchantId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return success(toPage(service.activities(ActivityOwnerVO.merchant(mallId, merchantId),
                new ShopWorkspaceVO.PageRequest(page, size)), ShopWorkspaceQueryController::toActivity));
    }

    /** 展示指定店铺活动以及该活动的组队记录。 */
    @GetMapping("/{activityId}")
    public ResponseEntity<Response<ShopWorkspaceDTO.ActivityDetail>> activity(
            @PathVariable String mallId, @RequestParam("merchantId") String merchantId, @PathVariable long activityId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        validateActivityId(activityId);
        var detail = service.activity(ActivityOwnerVO.merchant(mallId, merchantId), activityId,
                new ShopWorkspaceVO.PageRequest(page, size));
        var activity = toActivity(detail.activity());
        var statistics = detail.teamStatistics();
        return success(new ShopWorkspaceDTO.ActivityDetail(activity.activityId(), activity.activityName(),
                activity.goodsNames(), activity.status(), activity.startTime(), activity.endTime(),
                toPage(detail.teams(), ShopWorkspaceQueryController::toTeam),
                new OperationsWorkbenchDTO.TeamStatistics(statistics.totalTeams(), statistics.completedTeams(),
                        statistics.virtualCompletedTeams())));
    }

    /** 展示指定组队结果以及桥接商城查单所需的订单号和状态。 */
    @GetMapping("/{activityId}/teams/{teamId}")
    public ResponseEntity<Response<ShopWorkspaceDTO.TeamDetail>> team(
            @PathVariable String mallId, @RequestParam("merchantId") String merchantId, @PathVariable long activityId,
            @PathVariable String teamId, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        validateActivityId(activityId);
        if (!TEAM_ID.matcher(teamId).matches()) throw invalidParameter();
        var detail = service.team(ActivityOwnerVO.merchant(mallId, merchantId), activityId, teamId,
                new ShopWorkspaceVO.PageRequest(page, size));
        var team = toTeam(detail.team());
        return success(new ShopWorkspaceDTO.TeamDetail(team.teamId(), team.status(), team.targetCount(),
                team.completeCount(), toPage(detail.orders(),
                order -> new ShopWorkspaceDTO.Order(order.outTradeNo(), order.status().name())),
                team.virtualCompleted(), team.virtualCompletedCount()));
    }

    /** 参数或归属问题返回协议约定的状态。 */
    @ExceptionHandler(AppException.class)
    public ResponseEntity<Response<Void>> businessError(AppException failure) {
        if ("SHOP_RESOURCE_NOT_FOUND".equals(failure.getCode())) {
            return error(404, failure.getCode(), failure.getInfo());
        }
        if ("SHOP_SSO_INVALID_REQUEST".equals(failure.getCode())
                || ResponseCodeEnum.ILLEGAL_PARAMETER.getCode().equals(failure.getCode())) {
            return invalid();
        }
        return unavailable(failure);
    }

    /** 参数类型解析失败时统一使用400响应。 */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<Response<Void>> invalid() {
        return error(400, "SHOP_SSO_INVALID_REQUEST", "请核对工作区查询参数");
    }

    /** 查询暂时不可用时隐藏内部故障细节。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<Void>> unavailable(Exception failure) {
        log.warn("商铺工作区查询失败", failure);
        return error(503, "SHOP_WORKSPACE_UNAVAILABLE", "拼团工作区暂时不可用，请稍后重试");
    }

    private static void validateActivityId(long id) {
        if (id < 1) throw invalidParameter();
    }

    private static AppException invalidParameter() {
        return new AppException("SHOP_SSO_INVALID_REQUEST", "请核对工作区查询参数");
    }

    private static ShopWorkspaceDTO.Activity toActivity(ShopWorkspaceVO.Activity activity) {
        return new ShopWorkspaceDTO.Activity(Long.toString(activity.activityId()), activity.activityName(),
                activity.goodsNames(), activity.status().name(), isoTime(activity.startTime()), isoTime(activity.endTime()));
    }

    private static String isoTime(Instant time) {
        return time == null ? null : time.toString();
    }

    private static ShopWorkspaceDTO.Team toTeam(ShopWorkspaceVO.Team team) {
        return new ShopWorkspaceDTO.Team(team.teamId(), team.status().name(), team.targetCount(), team.completeCount(),
                team.virtualCompleted(), team.virtualCompletedCount());
    }

    private static <T, R> ShopWorkspaceDTO.Page<R> toPage(ShopWorkspaceVO.Page<T> page, Function<T, R> convert) {
        return new ShopWorkspaceDTO.Page<>(page.items().stream().map(convert).toList(), page.page(), page.size(),
                page.hasMore());
    }

    private static <T> ResponseEntity<Response<T>> success(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.<T>builder().code("0000").info("成功").data(data).build());
    }

    private static ResponseEntity<Response<Void>> error(int status, String code, String info) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(Response.<Void>builder().code(code).info(info).build());
    }
}
