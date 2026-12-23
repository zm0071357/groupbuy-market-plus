package groupbuy.ops.api.shop.access;

import groupbuy.ops.api.response.Response;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import groupbuy.ops.api.workbench.dto.OperationsWorkbenchDTO.TeamStatistics;

import java.util.List;

/** 单店工作区首批只读接口。 */
@RequestMapping("/workspace/api/v1/shop/activities")
public interface ShopWorkspaceQueryApi {
    /** 查看本店活动。 */
    @GetMapping
    ResponseEntity<Response<Page<Activity>>> activities(
            @RequestParam(defaultValue = "1") @Min(1) @Max(100000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size);

    /** 查看本店活动及其组队。 */
    @GetMapping("/{activityId}")
    ResponseEntity<Response<ActivityDetail>> activity(@PathVariable("activityId") @Min(1) long activityId,
            @RequestParam(defaultValue = "1") @Min(1) @Max(100000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size);

    /** 查看本店组队及拼团订单。 */
    @GetMapping("/{activityId}/teams/{teamId}")
    ResponseEntity<Response<TeamDetail>> team(@PathVariable("activityId") @Min(1) long activityId,
            @PathVariable("teamId") @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._-]{0,63}") String teamId,
            @RequestParam(defaultValue = "1") @Min(1) @Max(100000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size);

    /** 分页列表，页码从 1 开始。 */
    record Page<T>(List<T> items, int page, int size, boolean hasMore) {}

    /** 活动概览，时间使用 ISO-8601。 */
    record Activity(String activityId, String activityName, List<String> goodsNames, String status,
                    String startTime, String endTime) {}

    /** 活动与组队列表。 */
    record ActivityDetail(String activityId, String activityName, List<String> goodsNames, String status,
                          String startTime, String endTime, Page<Team> teams, TeamStatistics teamStatistics) {}

    /** 组队进度。 */
    record Team(String teamId, String status, int targetCount, int completeCount,
                boolean virtualCompleted, int virtualCompletedCount) {}

    /** 组队与拼团订单。 */
    record TeamDetail(String teamId, String status, int targetCount, int completeCount, Page<Order> orders,
                      boolean virtualCompleted, int virtualCompletedCount) {}

    /** 商城交易单号及拼团侧状态。 */
    record Order(String outTradeNo, String status) {}
}
