package groupbuy.ops.trigger.http;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.workbench.dto.OperationsWorkbenchDTO.*;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.cases.workbench.CommerceWorkbenchCase;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.domain.workbench.WorkbenchFilter;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopWorkspaceTokens;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.function.Function;

import static groupbuy.ops.trigger.http.WorkbenchDtoAssembler.page;

/** 从商城级或单店会话取可信归属后查询运营工作台。 */
@RestController
@ShopSsoEndpoint
@MerchantFeatureComponent
@RequestMapping("/workspace/api/v1")
public class CommerceWorkbenchController {
    private final MallOperationsSsoCaseService mallSessions;
    private final ShopSsoCaseService shopSessions;
    private final CommerceWorkbenchCase workbench;
    private final HttpServletRequest request;

    public CommerceWorkbenchController(MallOperationsSsoCaseService mallSessions, ShopSsoCaseService shopSessions,
            CommerceWorkbenchCase workbench, HttpServletRequest request) {
        this.mallSessions = mallSessions;
        this.shopSessions = shopSessions;
        this.workbench = workbench;
        this.request = request;
    }

    @GetMapping("/mall/daily-activities")
    public ResponseEntity<Response<Page<Daily>>> daily(@RequestParam(value = "merchantId", required = false) String merchantId,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(value = "page", defaultValue = "1") int pageNumber,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return mall(mallId -> page(workbench.daily(mallId, merchantId, status, from, to, pageNumber, size), WorkbenchDtoAssembler::daily));
    }

    @GetMapping("/mall/daily-activities/{id}")
    public ResponseEntity<Response<Daily>> dailyDetail(@PathVariable("id") String id) {
        return mall(mallId -> WorkbenchDtoAssembler.daily(workbench.dailyDetail(mallId, id)));
    }

    @GetMapping("/mall/campaigns")
    public ResponseEntity<Response<Page<Campaign>>> campaigns(@RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", defaultValue = "1") int pageNumber,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return mall(mallId -> page(workbench.campaigns(mallId, status, pageNumber, size), WorkbenchDtoAssembler::campaign));
    }

    @GetMapping("/mall/campaigns/{id}/submissions")
    public ResponseEntity<Response<Page<Submission>>> submissions(@PathVariable("id") long id,
            @RequestParam(value = "merchantId", required = false) String merchantId,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", defaultValue = "1") int pageNumber,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return mall(mallId -> page(workbench.submissions(mallId, id, merchantId, status, pageNumber, size),
                WorkbenchDtoAssembler::submission));
    }

    @GetMapping("/mall/shops")
    public ResponseEntity<Response<Page<Shop>>> shops(@RequestParam(value = "page", defaultValue = "1") int pageNumber,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return mall(mallId -> page(workbench.shops(mallId, pageNumber, size), WorkbenchDtoAssembler::shop));
    }

    @GetMapping("/mall/teams")
    public ResponseEntity<Response<Page<Team>>> mallTeams(@ModelAttribute TradeQuery query) {
        return mall(mallId -> page(workbench.teams(mallId, filter(query, query.merchantId())), WorkbenchDtoAssembler::team));
    }

    /** 返回当前筛选范围内各成团结果的计数。 */
    @GetMapping("/mall/team-statistics")
    public ResponseEntity<Response<TeamStatistics>> mallTeamStatistics(@ModelAttribute TradeQuery query) {
        return mall(mallId -> WorkbenchDtoAssembler.teamStatistics(
                workbench.teamStatistics(mallId, filter(query, query.merchantId()))));
    }

    @GetMapping("/mall/orders")
    public ResponseEntity<Response<Page<Order>>> mallOrders(@ModelAttribute TradeQuery query) {
        return mall(mallId -> page(workbench.orders(mallId, filter(query, query.merchantId())), WorkbenchDtoAssembler::order));
    }

    @GetMapping("/shop/home")
    public ResponseEntity<Response<Home>> home() {
        return shop(session -> WorkbenchDtoAssembler.home(workbench.home(session)));
    }

    @GetMapping("/shop/orders")
    public ResponseEntity<Response<Page<Order>>> shopOrders(@ModelAttribute TradeQuery query) {
        return shop(session -> page(workbench.orders(session.mallId(), filter(query, session.merchantId())),
                WorkbenchDtoAssembler::order));
    }

    private static WorkbenchFilter filter(TradeQuery query, String merchantId) {
        return WorkbenchFilter.trade(merchantId, query.activityId(), query.teamId(), blank(query.outTradeNo()),
                ("ALL".equals(query.status()) ? null : blank(query.status())), query.from(), query.to(), query.page() == null ? 1 : query.page(),
                query.size() == null ? 20 : query.size(), Instant.now());
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private <T> ResponseEntity<Response<T>> mall(Function<String,T> read) {
        String token = ShopWorkspaceTokens.require(request);
        var session = mallSessions.authorize(token);
        T value = read.apply(session.mallId());
        if (interactive()) {
            mallSessions.recordActivity(token);
        }
        return ok(value);
    }

    private <T> ResponseEntity<Response<T>> shop(Function<ShopWorkspaceSession,T> read) {
        String token = ShopWorkspaceTokens.require(request);
        var session = shopSessions.authorize(token, false);
        T value = read.apply(session);
        if (interactive()) {
            shopSessions.recordActivity(token, session);
        }
        return ok(value);
    }

    private boolean interactive() {
        return "interactive".equals(request.getHeader("X-Workspace-Activity"));
    }

    private static <T> ResponseEntity<Response<T>> ok(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
