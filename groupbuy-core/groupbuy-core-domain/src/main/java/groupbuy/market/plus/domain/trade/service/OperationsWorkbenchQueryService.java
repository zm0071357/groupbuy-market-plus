package groupbuy.market.plus.domain.trade.service;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopWorkspaceVO;
import groupbuy.market.plus.domain.trade.adapter.repository.OperationsWorkbenchRepository;
import groupbuy.market.plus.domain.trade.model.valobj.OperationsWorkbenchVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamCompletionStatisticsVO;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.regex.Pattern;

/** 统一工作台的商城归属、精确查单和日常浏览口径。 */
@Service
public class OperationsWorkbenchQueryService {
    private static final Pattern EXTERNAL_ORDER = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private static final Pattern TEAM_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private final OperationsWorkbenchRepository repository;

    public OperationsWorkbenchQueryService(OperationsWorkbenchRepository repository) {
        this.repository = repository;
    }

    /** 查询订单，带商城单号时忽略日期条件，仍约束商城、店铺及其他筛选。 */
    public ShopWorkspaceVO.Page<OperationsWorkbenchVO.Order> orders(
            String mallId, String merchantId, Long activityId, String teamId, String outTradeNo, String status,
            Instant from, Instant to, ShopWorkspaceVO.PageRequest page) {
        validateScope(mallId, merchantId, activityId, teamId);
        if (outTradeNo != null && !EXTERNAL_ORDER.matcher(outTradeNo).matches()) {
            throw invalid();
        }
        Integer statusCode = status == null ? null : enumValue(OrderStatusEnum.class, status).getCode();
        Instant now = Instant.now();
        var range = outTradeNo != null ? new TimeRange(null, null) : range(teamId, from, to, now);
        var query = new OperationsWorkbenchVO.Query(mallId, merchantId, activityId, teamId, outTradeNo,
                statusCode, range.from(), range.to(), page.fetchSize(), page.offset());
        return page.result(repository.orders(query, now));
    }

    /** 按开团时间查询，默认最近七天。 */
    public ShopWorkspaceVO.Page<OperationsWorkbenchVO.Team> teams(
            String mallId, String merchantId, Long activityId, String teamId, String status, Instant from, Instant to,
            ShopWorkspaceVO.PageRequest page) {
        validateScope(mallId, merchantId, activityId, teamId);
        Integer statusCode = status == null ? null : enumValue(OperationsWorkbenchVO.TeamState.class, status).queryCode();
        Instant now = Instant.now();
        var range = range(teamId, from, to, now);
        var query = new OperationsWorkbenchVO.Query(mallId, merchantId, activityId, teamId, null,
                statusCode, range.from(), range.to(), page.fetchSize(), page.offset());
        return page.result(repository.teams(query, now));
    }

    /** 按相同开团时间范围汇总，包含所有组队状态。 */
    public TeamCompletionStatisticsVO teamStatistics(
            String mallId, String merchantId, Long activityId, String teamId, Instant from, Instant to) {
        validateScope(mallId, merchantId, activityId, teamId);
        var range = range(teamId, from, to, Instant.now());
        return repository.teamStatistics(new OperationsWorkbenchVO.Query(mallId, merchantId, activityId, teamId,
                null, null, range.from(), range.to(), 0, 0));
    }

    /** 只汇总请求页的合法店铺标识，空输入和超出上限的输入拒绝。 */
    public List<OperationsWorkbenchVO.ShopCounts> shopCounts(String mallId, List<String> merchantIds) {
        if (merchantIds == null || merchantIds.isEmpty() || merchantIds.size() > 100) {
            throw invalid();
        }
        List<String> ids = merchantIds.stream().distinct().toList();
        for (String merchantId : ids) {
            ActivityOwnerVO.merchant(mallId, merchantId);
        }
        return repository.shopCounts(mallId, ids, Instant.now());
    }

    private static void validateScope(String mallId, String merchantId, Long activityId, String teamId) {
        if (!ActivityOwnerVO.isValidMallId(mallId) || (activityId != null && activityId < 1)
                || (teamId != null && !TEAM_ID.matcher(teamId).matches())) {
            throw invalid();
        }
        if (merchantId != null) {
            ActivityOwnerVO.merchant(mallId, merchantId);
        }
    }

    private static TimeRange range(String teamId, Instant from, Instant to, Instant now) {
        // 从历史订单下钻时已指定精确组队，沿用归属约束并跳过默认七天窗口。
        if (teamId != null && from == null && to == null) {
            return new TimeRange(null, null);
        }
        Instant upper = to == null ? now : to;
        Instant lower = from == null ? upper.minus(7, ChronoUnit.DAYS) : from;
        if (!lower.isBefore(upper)) {
            throw invalid();
        }
        return new TimeRange(lower, upper);
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, String value) {
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException failure) {
            throw invalid();
        }
    }

    private static AppException invalid() {
        return new AppException("SHOP_SSO_INVALID_REQUEST", "请核对工作台查询参数");
    }

    private record TimeRange(Instant from, Instant to) {}
}
