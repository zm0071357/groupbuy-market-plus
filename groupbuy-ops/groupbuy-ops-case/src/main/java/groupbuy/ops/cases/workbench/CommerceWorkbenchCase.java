package groupbuy.ops.cases.workbench;

import groupbuy.ops.domain.mall.operations.adapter.port.MallShopDirectoryPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.domain.workbench.CoreWorkbenchPort;
import groupbuy.ops.domain.workbench.OperationsWorkbenchRepository;
import groupbuy.ops.domain.workbench.WorkbenchFilter;
import groupbuy.ops.domain.workbench.WorkbenchViews.*;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 用可信会话归属聚合商城运营与商家运营查询。 */
@Service
@MerchantFeatureComponent
public class CommerceWorkbenchCase {
    private static final Set<String> DAILY_GROUPS = Set.of("CURRENT", "ABNORMAL", "UPCOMING", "ACTIVE", "ALL", "ENDED",
            "SCHEDULED", "ACTIVATING", "FAILED", "RESCHEDULE_REQUIRED", "ENDING");
    private static final Set<String> SUBMISSION_STATES = Set.of("PENDING", "REJECTED", "APPROVED", "AUDIT_TIMEOUT",
            "WITHDRAWN", "ACTIVE", "NOT_EFFECTIVE", "OFFLINE", "WAITING_VERIFICATION", "ENDING", "ENDED");
    private final OperationsWorkbenchRepository repository;
    private final CoreWorkbenchPort core;
    private final MallShopDirectoryPort directory;
    private final Clock clock;

    @Autowired
    public CommerceWorkbenchCase(OperationsWorkbenchRepository repository, CoreWorkbenchPort core, MallShopDirectoryPort directory) {
        this(repository, core, directory, Clock.systemUTC());
    }

    CommerceWorkbenchCase(OperationsWorkbenchRepository repository, CoreWorkbenchPort core,
                          MallShopDirectoryPort directory, Clock clock) {
        this.repository = repository;
        this.core = core;
        this.directory = directory;
        this.clock = clock;
    }

    /** 商城运营查询已首次发布的日常拼团。 */
    public Page<Daily> daily(String mallId, String merchantId, String status, Instant from, Instant to, int page, int size) {
        WorkbenchFilter.requirePaging(page, size);
        WorkbenchFilter.requireShopId(merchantId);
        String group = status == null ? "CURRENT" : status;
        if (!DAILY_GROUPS.contains(group) || (from != null && to != null && !from.isBefore(to))) {
            throw WorkbenchFilter.invalid();
        }
        var now = clock.instant();
        var rows = repository.daily(mallId, merchantId, group, now, from, to, offset(page, size), size + 1);
        var names = displayNames(mallId, rows.stream().limit(size).map(Daily::merchantId).distinct().toList());
        return Page.from(rows.stream().map(row -> dailyDisplay(row, now, names.get(row.merchantId()))).toList(), page, size);
    }

    /** 读取已发布且属于该商城的日常活动。 */
    public Daily dailyDetail(String mallId, String id) {
        var row = repository.publishedDaily(mallId, id).orElseThrow(CommerceWorkbenchCase::missing);
        return dailyDisplay(row, clock.instant(), displayNames(mallId, List.of(row.merchantId())).get(row.merchantId()));
    }

    /** 商城大促按整场读取。 */
    public Page<Campaign> campaigns(String mallId, String status, int page, int size) {
        WorkbenchFilter.requirePaging(page, size);
        if (status != null && !"ALL".equals(status) && !"PUBLISHED".equals(status) && !"ENDED".equals(status)) {
            throw WorkbenchFilter.invalid();
        }
        var rows = repository.campaigns(mallId, "ALL".equals(status) ? null : status, clock.instant(), offset(page, size), size + 1);
        return Page.from(rows, page, size);
    }

    /** 查看归属商城的大促报名及生效结果。 */
    public Page<Submission> submissions(String mallId, long campaignId, String merchantId, String status, int page, int size) {
        WorkbenchFilter.requirePaging(page, size);
        WorkbenchFilter.requireShopId(merchantId);
        if (campaignId < 1 || (status != null && !"ALL".equals(status) && !SUBMISSION_STATES.contains(status))) {
            throw WorkbenchFilter.invalid();
        }
        if (!repository.campaignExists(mallId, campaignId)) {
            throw missing();
        }
        var rows = repository.submissions(mallId, campaignId, merchantId, "ALL".equals(status) ? null : status,
                offset(page, size), size + 1);
        return Page.from(rows, page, size);
    }

    /** 批量拉取当前页已关联店铺的信息，商城目录故障时保留核心业务数据。 */
    public Page<Shop> shops(String mallId, int page, int size) {
        WorkbenchFilter.requirePaging(page, size);
        var rows = repository.shops(mallId, offset(page, size), size + 1);
        var visible = rows.stream().limit(size).toList();
        if (visible.isEmpty()) {
            return new Page<>(List.of(), page, size, false);
        }
        var counts = core.shopCounts(mallId, visible.stream().map(Shop::merchantId).toList()).stream()
                .collect(Collectors.toMap(ShopCounts::merchantId, item -> item));
        var metadata = metadata(mallId, visible);
        var items = visible.stream().map(shop -> {
            var current = metadata.get(shop.externalShopId());
            String name = current == null ? fallback(shop.shopName(), shop.externalShopId()) : current.shopName();
            if (current != null && !Objects.equals(shop.shopName(), name)) {
                repository.saveShopName(mallId, shop.merchantId(), name);
            }
            var count = counts.getOrDefault(shop.merchantId(), new ShopCounts(shop.merchantId(), 0, 0));
            return new Shop(shop.merchantId(), shop.externalShopId(), name,
                    current == null ? "UNKNOWN" : current.shopEligibility(), count.activeActivities(), count.activeTeams());
        }).toList();
        return new Page<>(items, page, size, rows.size() > size);
    }

    /** 读取工作区首页的本店活动，忽略任何浏览器传入的店铺标识。 */
    public Home home(ShopWorkspaceSession shop) {
        var known = repository.shopNames(shop.mallId(), List.of(shop.merchantId())).get(shop.merchantId());
        if (!Objects.equals(known, shop.shopName())) {
            repository.saveShopName(shop.mallId(), shop.merchantId(), shop.shopName());
        }
        return new Home(homeSection(shop, "ABNORMAL"), homeSection(shop, "UPCOMING"), homeSection(shop, "ACTIVE"));
    }

    private List<Daily> homeSection(ShopWorkspaceSession shop, String group) {
        Instant now = clock.instant();
        return repository.daily(shop.mallId(), shop.merchantId(), group, now, null, null, 0, 5)
                .stream().map(row -> dailyDisplay(row, now, shop.shopName())).toList();
    }

    /** 从核心查询同商城订单。 */
    public Page<Order> orders(String mallId, WorkbenchFilter filter) {
        var rows = core.orders(mallId, filter);
        var names = displayNames(mallId, rows.items().stream().map(Order::merchantId).distinct().toList());
        return new Page<>(rows.items().stream().map(order -> new Order(order.outTradeNo(), order.merchantId(),
                fallback(names.get(order.merchantId()), order.merchantId()), order.activityId(), order.activityName(),
                order.teamId(), order.payPrice(), order.lockedAt(), order.status(), order.teamStatus())).toList(),
                rows.page(), rows.size(), rows.hasMore());
    }

    /** 从核心查询同商城组队。 */
    public Page<Team> teams(String mallId, WorkbenchFilter filter) {
        var rows = core.teams(mallId, filter);
        var names = displayNames(mallId, rows.items().stream().map(Team::merchantId).distinct().toList());
        return new Page<>(rows.items().stream().map(team -> new Team(team.teamId(), team.merchantId(),
                fallback(names.get(team.merchantId()), team.merchantId()), team.activityId(), team.activityName(),
                team.status(), team.targetCount(), team.completeCount(), team.startedAt(), team.endTime(),
                team.virtualCompleted(), team.virtualCompletedCount())).toList(),
                rows.page(), rows.size(), rows.hasMore());
    }

    /** 在当前商城的组队范围内返回所有状态的统计。 */
    public TeamStatistics teamStatistics(String mallId, WorkbenchFilter filter) {
        return core.teamStatistics(mallId, filter);
    }

    private Map<String, MallShopDirectoryPort.ShopMetadata> metadata(String mallId, List<Shop> visible) {
        try {
            return directory.lookup(mallId, visible.stream().map(Shop::externalShopId).toList());
        } catch (ShopSsoException failure) {
            if (failure.status() != 503) {
                throw failure;
            }
            return Map.of();
        }
    }

    private Map<String, String> displayNames(String mallId, List<String> ids) {
        Map<String, String> names = new HashMap<>(repository.shopNames(mallId, ids));
        var missing = repository.shopsByIds(mallId, ids.stream().filter(id -> !names.containsKey(id)).toList());
        if (missing.isEmpty()) {
            return names;
        }
        var current = metadata(mallId, missing);
        for (var shop : missing) {
            var info = current.get(shop.externalShopId());
            if (info != null) {
                repository.saveShopName(mallId, shop.merchantId(), info.shopName());
            }
            names.put(shop.merchantId(), info == null ? shop.externalShopId() : info.shopName());
        }
        return names;
    }

    private static Daily dailyDisplay(Daily row, Instant now, String name) {
        String status = "ACTIVE".equals(row.status()) && !row.settings().endTime().isAfter(now) ? "ENDED" : row.status();
        return new Daily(row.id(), row.merchantId(), fallback(name, fallback(row.shopName(), row.merchantId())), row.version(), status,
                row.goodsName(), row.originalPrice(), row.settings(), row.activityId(), row.reason());
    }

    private static String fallback(String name, String id) {
        return name == null || name.isBlank() ? id : name;
    }

    private static int offset(int page, int size) {
        return (page - 1) * size;
    }

    private static ShopSsoException missing() {
        return new ShopSsoException(404, "SHOP_RESOURCE_NOT_FOUND", "该活动不存在或已不可访问");
    }
}
