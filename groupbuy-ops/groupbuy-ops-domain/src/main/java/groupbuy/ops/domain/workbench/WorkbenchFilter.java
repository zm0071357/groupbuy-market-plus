package groupbuy.ops.domain.workbench;

import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** 跨店或单店经营查询的分页和时间范围。 */
public record WorkbenchFilter(String merchantId, Long activityId, String teamId, String outTradeNo,
                              String status, Instant from, Instant to, int page, int size) {
    /** 按完整商城单号可精准查找，否则按锁单或开团时间浏览。 */
    public static WorkbenchFilter trade(String merchantId, Long activityId, String teamId, String outTradeNo, String status,
                                        Instant from, Instant to, int page, int size, Instant now) {
        requirePaging(page, size);
        requireShopId(merchantId);
        if ((activityId != null && activityId < 1)
                || (teamId != null && !teamId.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}"))
                || (status != null && !status.matches("[A-Z_]{1,25}"))) {
            throw invalid();
        }
        if (outTradeNo != null) {
            if (!outTradeNo.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) {
                throw invalid();
            }
            return new WorkbenchFilter(merchantId, null, null, outTradeNo, null, null, null, page, size);
        }
        if (teamId != null && from == null && to == null) {
            return new WorkbenchFilter(merchantId, activityId, teamId, null, status, null, null, page, size);
        }
        Instant end = to == null ? now : to;
        Instant start = from == null ? end.minus(7, ChronoUnit.DAYS) : from;
        if (!start.isBefore(end)) {
            throw invalid();
        }
        return new WorkbenchFilter(merchantId, activityId, teamId, null, status, start, end, page, size);
    }

    /** 店铺筛选沿用商城授予单店会话时的标识约定。 */
    public static void requireShopId(String merchantId) {
        if (merchantId != null && !ShopAuthorization.validValue(merchantId)) {
            throw invalid();
        }
    }

    /** 将缺少或过大的分页请求统一为参数错误。 */
    public static void requirePaging(int page, int size) {
        if (page < 1 || page > 100000 || size < 1 || size > 100) {
            throw invalid();
        }
    }

    /** 工作台筛选参数不合法。 */
    public static ShopSsoException invalid() {
        return new ShopSsoException(400, "WORKBENCH_INVALID_QUERY", "请核对筛选条件和分页范围");
    }
}
