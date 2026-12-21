package groupbuy.ops.domain.shop.onboarding.adapter.repository;

import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationVO;

import java.time.Instant;
import java.util.List;

/** 存取商铺审核通知及其投递租约。 */
public interface IShopNotificationRepository {
    /** 按编号扫描已到期且未被有效租约占用的任务。 */
    List<ShopNotificationVO> due(Instant now, int maxAttempts, int limit);

    /** 仅在候选仍可执行时取得一轮租约。 */
    boolean claim(long id, String leaseId, Instant now, Instant leaseUntil, int expectedAttempts, int maxAttempts);

    /** 仅租约持有者可确认成功。 */
    boolean succeed(long id, String leaseId, Instant now);

    /** 仅租约持有者可安排下一次执行或记录失败终态。 */
    boolean fail(long id, String leaseId, Instant nextAttempt, boolean terminal, Instant now);
}
