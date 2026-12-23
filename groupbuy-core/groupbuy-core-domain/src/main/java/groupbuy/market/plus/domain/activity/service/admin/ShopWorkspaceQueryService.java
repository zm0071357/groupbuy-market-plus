package groupbuy.market.plus.domain.activity.service.admin;

import groupbuy.market.plus.domain.activity.adapter.repository.ShopWorkspaceRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopWorkspaceVO;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/** 组织指定商铺的活动列表、组队和订单详情查询。 */
@Service
public class ShopWorkspaceQueryService {
    private final ShopWorkspaceRepository repository;

    public ShopWorkspaceQueryService(ShopWorkspaceRepository repository) {
        this.repository = repository;
    }

    /** 查询本店实际活动并批量补齐商品名称。 */
    public ShopWorkspaceVO.Page<ShopWorkspaceVO.Activity> activities(ActivityOwnerVO owner, ShopWorkspaceVO.PageRequest page) {
        var activities = page.result(repository.activities(owner, page));
        var ids = activities.items().stream().map(ShopWorkspaceVO.ActivityRecord::activityId).toList();
        var goods = repository.products(owner, ids);
        Instant now = Instant.now();
        var items = activities.items().stream()
                .map(record -> record.view(goods.getOrDefault(record.activityId(), List.of()), now)).toList();
        return new ShopWorkspaceVO.Page<>(items, activities.page(), activities.size(), activities.hasMore());
    }

    /** 查询本店活动与该活动的组队。 */
    public ShopWorkspaceVO.ActivityDetail activity(ActivityOwnerVO owner, long activityId, ShopWorkspaceVO.PageRequest page) {
        var record = repository.activity(owner, activityId);
        if (record == null) throw missing();
        var goods = repository.products(owner, List.of(activityId)).getOrDefault(activityId, List.of());
        return new ShopWorkspaceVO.ActivityDetail(record.view(goods, Instant.now()),
                page.result(repository.teams(owner, activityId, page)), repository.teamStatistics(owner, activityId));
    }

    /** 查询目标组队与它的订单，组队和订单沿用同一个店铺及活动范围。 */
    public ShopWorkspaceVO.TeamDetail team(ActivityOwnerVO owner, long activityId, String teamId,
                                           ShopWorkspaceVO.PageRequest page) {
        var team = repository.team(owner, activityId, teamId);
        if (team == null) throw missing();
        return new ShopWorkspaceVO.TeamDetail(team, page.result(repository.orders(owner, activityId, teamId, page)));
    }

    private static AppException missing() {
        return new AppException("SHOP_RESOURCE_NOT_FOUND", "未找到该记录");
    }
}
