package groupbuy.ops.domain.activity.daily.model.entity;

import groupbuy.ops.domain.activity.model.valobj.ActivityAudienceRule;
import groupbuy.ops.domain.activity.model.valobj.ActivityCustomerRule;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 店铺自主日常拼团，一个活动保存一个 SKU、最终价格与排期。 */
public record ShopDailyActivity(String id, String mallId, String merchantId, String externalShopId, long version,
                                Status status, Spec spec, String goodsName, BigDecimal originalPrice,
                                String publicationId, String activityId, String reason, Instant nextAttemptAt) {
    /** 团一团的排期及处理状态。 */
    public enum Status { DRAFT, SCHEDULED, ACTIVATING, ACTIVE, RESCHEDULE_REQUIRED, ENDING, ENDED, FAILED }

    /** 保存时的完整经营配置，时间含时区。 */
    public record Spec(String skuId, String name, String playType, Instant startTime, Instant endTime,
                       int validMinutes, int userLimit, List<Tier> tiers, BigDecimal skipGroupPrice,
                       Integer customerNewDays, Integer customerMaxCompletedOrders, String requiredAudienceTagId, List<String> requiredAudienceTagIds, String audienceTagMatchMode) {

        /** 旧活动配置缺少门槛时，老带新使用默认值。 */
        public Spec {
            var audience = ActivityAudienceRule.of(requiredAudienceTagId, requiredAudienceTagIds, audienceTagMatchMode);
            requiredAudienceTagId = audience.singleTagId();
            requiredAudienceTagIds = audience.tagIds();
            audienceTagMatchMode = audience.matchMode();
            if ("OLD_BRINGS_NEW".equals(playType)) {
                var rule = ActivityCustomerRule.withDefaults(customerNewDays, customerMaxCompletedOrders);
                customerNewDays = rule.newDays();
                customerMaxCompletedOrders = rule.maxCompletedOrders();
            } else {
                customerNewDays = null;
                customerMaxCompletedOrders = null;
            }
        }

        /** 兼容此前的单标签配置。 */
        public Spec(String skuId, String name, String playType, Instant startTime, Instant endTime,
                    int validMinutes, int userLimit, List<Tier> tiers, BigDecimal skipGroupPrice,
                    Integer customerNewDays, Integer customerMaxCompletedOrders, String requiredAudienceTagId) {
            this(skuId, name, playType, startTime, endTime, validMinutes, userLimit, tiers, skipGroupPrice,
                    customerNewDays, customerMaxCompletedOrders, requiredAudienceTagId, null, null);
        }

        /** 兼容不限人群的日常活动配置。 */
        public Spec(String skuId, String name, String playType, Instant startTime, Instant endTime,
                    int validMinutes, int userLimit, List<Tier> tiers, BigDecimal skipGroupPrice,
                    Integer customerNewDays, Integer customerMaxCompletedOrders) {
            this(skuId, name, playType, startTime, endTime, validMinutes, userLimit, tiers, skipGroupPrice,
                    customerNewDays, customerMaxCompletedOrders, null);
        }

        public Spec(String skuId, String name, String playType, Instant startTime, Instant endTime,
                    int validMinutes, int userLimit, List<Tier> tiers, BigDecimal skipGroupPrice) {
            this(skuId, name, playType, startTime, endTime, validMinutes, userLimit, tiers, skipGroupPrice, null, null);
        }
    }

    /** 同一 SKU 下某档的最终实付金额，团长价为空表示沿用团员价。 */
    public record Tier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice, Integer minimumRealPaidCount) {
        public Tier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice) {
            this(targetCount, memberPrice, leaderPrice, null);
        }
    }

    /** 原子替换尚未开场活动的完整配置。 */
    public ShopDailyActivity revise(Spec revised, String skuName, BigDecimal quote) {
        return new ShopDailyActivity(id, mallId, merchantId, externalShopId, version + 1, status,
                revised, skuName, quote, publicationId, activityId, null, status == Status.SCHEDULED ? revised.startTime() : null);
    }

    /** 发布新排期时创建独立核心幂等键，之前的排期不能晚到后重新生效。 */
    public ShopDailyActivity schedule() {
        return new ShopDailyActivity(id, mallId, merchantId, externalShopId, version + 1, Status.SCHEDULED,
                spec, goodsName, originalPrice, UUID.randomUUID().toString(), null, null, spec.startTime());
    }

    /** 切换活动状态或重试时间，保留已经保存的价格及配置。 */
    public ShopDailyActivity move(Status target, String coreId, String detail, Instant next) {
        return new ShopDailyActivity(id, mallId, merchantId, externalShopId, version + 1, target, spec,
                goodsName, originalPrice, publicationId, coreId, detail, next);
    }
}
