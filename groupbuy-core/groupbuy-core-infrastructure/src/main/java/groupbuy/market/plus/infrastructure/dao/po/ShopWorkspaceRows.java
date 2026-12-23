package groupbuy.market.plus.infrastructure.dao.po;

import lombok.Data;

import java.util.Date;

/** 工作区查询返回的最小行数据。 */
public final class ShopWorkspaceRows {
    private ShopWorkspaceRows() {}

    @Data
    public static class Activity {
        private long activityId;
        private String activityName;
        private Integer status;
        private Boolean openingEnabled;
        private Date startTime;
        private Date endTime;
    }

    @Data
    public static class Product {
        private long activityId;
        private String goodsName;
    }

    @Data
    public static class Team {
        private String teamId;
        private Integer status;
        private int targetCount;
        private int completeCount;
        private boolean virtualCompleted;
        private int virtualCompletedCount;
    }

    @Data
    public static class Order {
        private String outTradeNo;
        private Integer status;
    }
}
