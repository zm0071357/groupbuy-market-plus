package groupbuy.ops.domain.shop.onboarding.adapter.port;

/** 为审核中开户的商铺准备联系人的登录身份及访问授权。 */
public interface IShopContactEnrollmentPort {

    /** 加入开户事务，为该商铺自动开立联系人账号或挂起既有账号的授权。 */
    void prepareAccess(long shopAccountId, String email);
}
