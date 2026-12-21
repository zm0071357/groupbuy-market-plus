package groupbuy.ops.domain.shop.onboarding.adapter.port;

/** 读取拼团核心中的商城启用状态。 */
public interface IShopMallStatusPort {
    /** 已登记并启用时返回 true，远程异常由适配器反馈。 */
    boolean isEnabled(String mallId);
}
