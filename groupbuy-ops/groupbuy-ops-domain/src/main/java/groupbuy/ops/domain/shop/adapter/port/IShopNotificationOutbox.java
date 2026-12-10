package groupbuy.ops.domain.shop.adapter.port;

import groupbuy.ops.domain.shop.model.entity.ShopOnboardingApplicationEntity;

/** 随审核结果事务持久化通知任务。 */
public interface IShopNotificationOutbox {
    /** 驳回创建商城回调任务，开户成功同时创建邮件及商城回调任务。 */
    void recordReview(ShopOnboardingApplicationEntity application);
}
