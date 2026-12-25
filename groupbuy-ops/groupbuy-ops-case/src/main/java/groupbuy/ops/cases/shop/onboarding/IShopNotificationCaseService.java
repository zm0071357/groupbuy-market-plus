package groupbuy.ops.cases.shop.onboarding;

/** 补偿商铺开户发信和商城回调。 */
public interface IShopNotificationCaseService {

    /** 执行一批到期通知任务。 */
    void retryDue();
}
