package groupbuy.ops.api.activity.daily;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import groupbuy.ops.api.activity.AudienceTagIdsDeserializer;
import groupbuy.ops.api.activity.CustomerRuleIntegerDeserializer;
import groupbuy.ops.api.activity.VirtualGroupMinimumDeserializer;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 单店日常拼团选品、配置和经营操作。 */
@RequestMapping("/workspace/api/v1/shop/daily-activities")
public interface ShopDailyActivityApi {
    String ACTIVITY_ID = "[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}";

    /** 查询本店的日常活动。 */
    @GetMapping
    ResponseEntity<Response<Page>> list(@RequestParam(name = "page", defaultValue = "1") @Min(1) @Max(100000) int page,
                                       @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size);

    /** 查询本店单条日常活动。 */
    @GetMapping("/{id}")
    ResponseEntity<Response<Activity>> detail(@PathVariable("id") @Pattern(regexp = ACTIVITY_ID) String id);

    /** 查询本店可选择的日常拼团玩法和辅助算价方式。 */
    @GetMapping("/activity-policy")
    ResponseEntity<Response<ActivityPolicy>> activityPolicy();

    /** 商城及平台授权合并后可用的日常玩法和优惠方式。 */
    record ActivityPolicy(List<String> allowedPlayTypes, List<String> allowedDiscountStrategies) {}

    /** 按商城 SKU 服务查询本店可选商品。 */
    @GetMapping("/skus")
    ResponseEntity<Response<SkuPage>> search(@RequestParam(name = "keyword", required = false) @Size(max = 64) String keyword,
            @RequestParam(name = "cursor", required = false) @Size(max = 256) String cursor,
            @RequestParam(name = "limit", defaultValue = "20") @Min(1) @Max(100) int limit);

    /** 保存日常活动草稿。 */
    @PostMapping
    ResponseEntity<Response<Activity>> create(@Valid @RequestBody Save request);

    /** 在开场前替换完整配置。 */
    @PutMapping("/{id}")
    ResponseEntity<Response<Activity>> update(@PathVariable("id") @Pattern(regexp = ACTIVITY_ID) String id,
                                              @Valid @RequestBody Save request);

    /** 提交日常活动排期。 */
    @PostMapping("/{id}/publish")
    ResponseEntity<Response<Activity>> publish(@PathVariable("id") @Pattern(regexp = ACTIVITY_ID) String id,
                                               @Valid @RequestBody Version request);

    /** 提前结束本店已开场活动。 */
    @PostMapping("/{id}/end")
    ResponseEntity<Response<Activity>> end(@PathVariable("id") @Pattern(regexp = ACTIVITY_ID) String id,
                                           @Valid @RequestBody Version request);

    /** 档位中的价格单位为元，团长价为空时使用团员价。 */
    record Tier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice,
                @JsonDeserialize(using = VirtualGroupMinimumDeserializer.class) Integer minimumRealPaidCount) {
        public Tier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice) {
            this(targetCount, memberPrice, leaderPrice, null);
        }
    }

    /** 成功保存时全量替换，修改时必须提供当前版本。 */
    record Save(Long version, String skuId, String name, String playType, Instant startTime, Instant endTime,
                int validMinutes, int userLimit, @Size(max = 10) List<Tier> tiers, BigDecimal skipGroupPrice,
                @JsonDeserialize(using = CustomerRuleIntegerDeserializer.class) Integer customerNewDays,
                @JsonDeserialize(using = CustomerRuleIntegerDeserializer.class) Integer customerMaxCompletedOrders,
                String requiredAudienceTagId,
                @JsonDeserialize(using = AudienceTagIdsDeserializer.class) List<String> requiredAudienceTagIds,
                String audienceTagMatchMode) {}

    /** 经营操作必须使用当前版本。 */
    record Version(@Min(1) long version) {}

    /** 店铺活动配置、排期及核心活动编号。 */
    record Activity(String id, long version, String status, String skuId, String goodsName, BigDecimal originalPrice,
                    String name, String playType, Instant startTime, Instant endTime, int validMinutes, int userLimit,
                    List<Tier> tiers, BigDecimal skipGroupPrice, String activityId, String reason,
                    Integer customerNewDays, Integer customerMaxCompletedOrders, String requiredAudienceTagId,
                    List<String> requiredAudienceTagIds, String audienceTagMatchMode) {}

    /** 日常活动列表，页码从 1 开始。 */
    record Page(List<Activity> items, int page, int size, boolean hasMore) {}

    /** 选品所需的商城数据。 */
    record Sku(String skuId, String name, String specification, String imageUrl, BigDecimal originalPrice, String status) {}

    /** 商城选品游标结果。 */
    record SkuPage(List<Sku> items, String nextCursor) {}
}
