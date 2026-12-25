package groupbuy.ops.trigger.http;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.activity.daily.ShopDailyActivityApi;
import groupbuy.ops.cases.activity.daily.ShopDailyCaseService;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.daily.service.ShopDailyRules;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopWorkspaceTokens;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Function;

/** 使用实时核验后的单店会话操作日常拼团。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class ShopDailyActivityController implements ShopDailyActivityApi {
    private final ShopSsoCaseService authentication;
    private final ShopDailyCaseService activities;
    private final HttpServletRequest request;

    public ShopDailyActivityController(ShopSsoCaseService authentication, ShopDailyCaseService activities,
                                       HttpServletRequest request) {
        this.authentication = authentication;
        this.activities = activities;
        this.request = request;
    }

    @Override
    public ResponseEntity<Response<Page>> list(int page, int size) {
        return execute(false, session -> {
            var data = activities.list(session, page, size);
            return new Page(data.items().stream().map(ShopDailyActivityController::view).toList(),
                    data.page(), data.size(), data.hasMore());
        });
    }

    @Override
    public ResponseEntity<Response<Activity>> detail(String id) {
        return execute(false, session -> view(activities.detail(session, id)));
    }

    @Override
    public ResponseEntity<Response<ActivityPolicy>> activityPolicy() {
        return execute(false, session -> {
            var policy = activities.activityPolicy(session);
            return new ActivityPolicy(policy.playTypes(), policy.discountStrategies());
        });
    }

    @Override
    public ResponseEntity<Response<SkuPage>> search(String keyword, String cursor, int limit) {
        return execute(false, session -> {
            var data = activities.search(session, keyword, cursor, limit);
            return new SkuPage(data.items().stream().map(item -> new Sku(item.skuId(), item.name(),
                    item.specification(), item.imageUrl(), item.originalPrice(), item.status())).toList(), data.nextCursor());
        });
    }

    @Override
    public ResponseEntity<Response<Activity>> create(Save request) {
        return execute(true, session -> view(activities.create(session, spec(request))));
    }

    @Override
    public ResponseEntity<Response<Activity>> update(String id, Save request) {
        return execute(true, session -> {
            if (request.version() == null || request.version() < 1) {
                throw ShopDailyRules.invalid("请提供当前活动版本");
            }
            boolean audienceProvided = request.requiredAudienceTagId() != null || request.requiredAudienceTagIds() != null;
            return view(activities.edit(session, id, request.version(), spec(request), audienceProvided));
        });
    }

    @Override
    public ResponseEntity<Response<Activity>> publish(String id, Version request) {
        return execute(true, session -> view(activities.publish(session, id, request.version())));
    }

    @Override
    public ResponseEntity<Response<Activity>> end(String id, Version request) {
        return execute(true, session -> view(activities.end(session, id, request.version())));
    }

    private <T> ResponseEntity<Response<T>> execute(boolean write, Function<ShopWorkspaceSession, T> action) {
        String token = ShopWorkspaceTokens.require(request);
        var session = authentication.authorize(token, false);
        T value = action.apply(session);
        if (write || "interactive".equals(request.getHeader("X-Workspace-Activity"))) {
            authentication.recordActivity(token, session);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(value));
    }

    private static ShopDailyActivity.Spec spec(Save request) {
        if (request.tiers() == null || request.tiers().stream().anyMatch(java.util.Objects::isNull)) {
            throw ShopDailyRules.invalid("请填写活动档位");
        }
        try {
            return new ShopDailyActivity.Spec(request.skuId(), request.name(), request.playType(), request.startTime(),
                    request.endTime(), request.validMinutes(), request.userLimit(), request.tiers().stream()
                    .map(tier -> new ShopDailyActivity.Tier(tier.targetCount(), tier.memberPrice(), tier.leaderPrice(),
                            tier.minimumRealPaidCount())).toList(),
                    request.skipGroupPrice(), request.customerNewDays(), request.customerMaxCompletedOrders(),
                    request.requiredAudienceTagId(), request.requiredAudienceTagIds(), request.audienceTagMatchMode());
        } catch (MerchantException failure) {
            throw ShopDailyRules.invalid(failure.getMessage());
        }
    }

    private static Activity view(ShopDailyActivity row) {
        var data = row.spec();
        return new Activity(row.id(), row.version(), row.status().name(), data.skuId(), row.goodsName(), row.originalPrice(),
                data.name(), data.playType(), data.startTime(), data.endTime(), data.validMinutes(), data.userLimit(),
                data.tiers().stream().map(tier -> new Tier(tier.targetCount(), tier.memberPrice(), tier.leaderPrice(),
                            tier.minimumRealPaidCount())).toList(),
                data.skipGroupPrice(), row.activityId(), row.reason(), data.customerNewDays(), data.customerMaxCompletedOrders(),
                data.requiredAudienceTagId(), data.requiredAudienceTagIds(), data.audienceTagMatchMode());
    }
}
