package groupbuy.ops.trigger.http;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.shop.access.ShopWorkspaceQueryApi;
import groupbuy.ops.cases.shop.access.ShopWorkspaceQueryCase;
import groupbuy.ops.domain.shop.access.adapter.port.ShopWorkspaceQueryPort;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopWorkspaceTokens;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Function;

/** 单店工作区活动、组队和订单查询入口。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class ShopWorkspaceQueryController implements ShopWorkspaceQueryApi {
    private final ShopWorkspaceQueryCase queries;
    private final HttpServletRequest request;

    public ShopWorkspaceQueryController(ShopWorkspaceQueryCase queries, HttpServletRequest request) {
        this.queries = queries;
        this.request = request;
    }

    @Override
    public ResponseEntity<Response<Page<Activity>>> activities(int page, int size) {
        var result = queries.activities(token(), interactive(), page, size);
        return response(convert(result, row -> new Activity(row.activityId(), row.activityName(), row.goodsNames(),
                row.status(), row.startTime(), row.endTime())));
    }

    @Override
    public ResponseEntity<Response<ActivityDetail>> activity(long activityId, int page, int size) {
        var result = queries.activity(token(), interactive(), activityId, page, size);
        return response(new ActivityDetail(result.activityId(), result.activityName(), result.goodsNames(),
                result.status(), result.startTime(), result.endTime(), convert(result.teams(),
                row -> new Team(row.teamId(), row.status(), row.targetCount(), row.completeCount(),
                        row.virtualCompleted(), row.virtualCompletedCount())),
                result.teamStatistics() == null ? null : WorkbenchDtoAssembler.teamStatistics(result.teamStatistics())));
    }

    @Override
    public ResponseEntity<Response<TeamDetail>> team(long activityId, String teamId, int page, int size) {
        var result = queries.team(token(), interactive(), activityId, teamId, page, size);
        return response(new TeamDetail(result.teamId(), result.status(), result.targetCount(), result.completeCount(),
                convert(result.orders(), row -> new Order(row.outTradeNo(), row.status())),
                result.virtualCompleted(), result.virtualCompletedCount()));
    }

    private String token() {
        return ShopWorkspaceTokens.require(request);
    }

    private boolean interactive() {
        return "interactive".equals(request.getHeader("X-Workspace-Activity"));
    }

    private static <S, T> Page<T> convert(ShopWorkspaceQueryPort.Page<S> page, Function<S, T> convert) {
        return new Page<>(page.items().stream().map(convert).toList(), page.page(), page.size(), page.hasMore());
    }

    private static <T> ResponseEntity<Response<T>> response(T result) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(result));
    }
}
