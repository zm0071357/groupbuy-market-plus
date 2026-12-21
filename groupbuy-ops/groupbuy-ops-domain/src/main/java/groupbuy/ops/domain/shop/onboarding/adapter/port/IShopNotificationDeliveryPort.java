package groupbuy.ops.domain.shop.onboarding.adapter.port;

import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationVO;

/** 向联系人或所属商城投递持久化的审核事件。 */
public interface IShopNotificationDeliveryPort {
    /** 发信或回调成功后返回，未确认结果时抛出异常供任务重试。 */
    void send(ShopNotificationVO notification);
}
