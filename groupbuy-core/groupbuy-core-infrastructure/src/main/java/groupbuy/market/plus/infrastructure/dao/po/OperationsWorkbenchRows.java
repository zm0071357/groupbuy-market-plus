package groupbuy.market.plus.infrastructure.dao.po;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

/** 工作台查询所需的最小字段投影。 */
public final class OperationsWorkbenchRows {
    private OperationsWorkbenchRows() {}

    @Data
    public static class Order {
        private String outTradeNo;
        private String merchantId;
        private long activityId;
        private String activityName;
        private String teamId;
        private BigDecimal payPrice;
        private Instant lockedAt;
        private int status;
        private Integer teamStatus;
    }

    @Data
    public static class Team {
        private String teamId;
        private String merchantId;
        private long activityId;
        private String activityName;
        private int status;
        private int targetCount;
        private int completeCount;
        private Instant startedAt;
        private Instant endTime;
    }

    @Data
    public static class Count {
        private String merchantId;
        private long total;
    }
}
