package groupbuy.ops.cases.shop.access;

import groupbuy.ops.domain.shop.access.adapter.port.ShopWorkspaceQueryPort;
import groupbuy.ops.domain.shop.access.adapter.port.ShopWorkspaceQueryPort.*;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

import java.util.function.Function;

/** 每次核验单店会话后读取本店的拼团数据。 */
@MerchantFeatureComponent
@Service
public class ShopWorkspaceQueryCase {
    private final ShopSsoCaseService authentication;
    private final ShopWorkspaceQueryPort core;

    public ShopWorkspaceQueryCase(ShopSsoCaseService authentication, ShopWorkspaceQueryPort core) {
        this.authentication = authentication;
        this.core = core;
    }

    /** 读取当前店铺的活动列表。 */
    public Page<Activity> activities(String token, boolean interactive, int page, int size) {
        return query(token, interactive, shop -> core.activities(shop.mallId(), shop.merchantId(), page, size));
    }

    /** 读取当前店铺活动及组队。 */
    public ActivityDetail activity(String token, boolean interactive, long activityId, int page, int size) {
        return query(token, interactive, shop -> core.activity(shop.mallId(), shop.merchantId(), activityId, page, size));
    }

    /** 读取当前店铺的组队及拼团订单。 */
    public TeamDetail team(String token, boolean interactive, long activityId, String teamId, int page, int size) {
        return query(token, interactive, shop -> core.team(shop.mallId(), shop.merchantId(), activityId, teamId, page, size));
    }

    private <T> T query(String token, boolean interactive, Function<ShopWorkspaceSession, T> operation) {
        var session = authentication.authorize(token, false);
        T result = operation.apply(session);
        if (interactive) {
            authentication.recordActivity(token, session);
        }
        return result;
    }
}
