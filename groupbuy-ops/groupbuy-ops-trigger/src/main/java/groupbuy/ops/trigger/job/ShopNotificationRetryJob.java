package groupbuy.ops.trigger.job;

import groupbuy.ops.cases.shop.onboarding.IShopNotificationCaseService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;

/** 定期补偿商铺审核通知的两个渠道。 */
public class ShopNotificationRetryJob {

    @Resource
    private IShopNotificationCaseService notifications;

    /** 按固定间隔扫描到期任务。 */
    @Scheduled(fixedDelayString = "${GROUPBUY_SHOP_NOTIFICATION_RETRY_INTERVAL_MS:10000}")
    public void retry() {
        notifications.retryDue();
    }
}
