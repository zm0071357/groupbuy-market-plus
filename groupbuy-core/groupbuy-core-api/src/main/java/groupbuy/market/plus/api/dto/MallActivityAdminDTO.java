package groupbuy.market.plus.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** 商城管理本商城商家商品与普通拼团活动的接口对象。 */
public final class MallActivityAdminDTO {

    private MallActivityAdminDTO() {}

    /** 同步商品名称及原价，金额单位为元。 */
    public record ProductRequest(String name, BigDecimal originalPrice, Boolean enabled) {
        public ProductRequest(String name, BigDecimal originalPrice) {
            this(name, originalPrice, null);
        }
    }

    /** 同步后的商品，其中 goodsId 为商城侧商品号。 */
    public record Product(Long id, String goodsId, String name, BigDecimal originalPrice) {}

    /** 普通团配置，活动时间带时区，成团有效期以分钟计。 */
    public record Draft(String name, String goodsId, Instant startTime, Instant endTime,
                        Integer targetCount, BigDecimal memberPrice, Integer validMinutes, Integer userLimit) {}

    /** 预览后返回规范化配置和团长价格，金额单位为元。 */
    public record Preview(Draft draft, BigDecimal leaderPrice) {}

    /** 活动管理记录，未发布时 activityId 为空。 */
    public record Activity(Long id, Long activityId, String state, Draft draft) {}

    /** 创建时返回草稿编号，发布时返回活动编号。 */
    public record Id(Long id) {}
}
