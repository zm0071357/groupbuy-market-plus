package groupbuy.ops.domain.shop.onboarding.adapter.repository;

import groupbuy.ops.domain.account.merchant.adapter.repository.IMerchantAccountRepository.UsernameAllocation;
import groupbuy.ops.domain.shop.onboarding.model.valobj.AuthorizedShopVO;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopMembershipStatusEnum;

import java.util.List;
import java.util.Optional;

/** 读写开户联系人状态及其商铺授权。 */
public interface IShopContactRepository {

    /** 随 READ_COMMITTED 开户事务写入账号身份和待确认授权。 */
    void prepareMembership(long shopAccountId, String email, UsernameAllocation usernameAllocation);

    /** 原子完成密码初始化、已验证邮箱登记和首次商铺授权，已激活时返回 false。 */
    boolean activate(long accountId, String email, String passwordHash);

    /** 判断商家账号是否有可以确认的商铺授权。 */
    boolean hasPendingConfirmation(long accountId);

    /** 查询账号在指定状态下可见的一批商铺，按商铺账号编号升序。 */
    List<AuthorizedShopVO> list(long accountId, ShopMembershipStatusEnum status, long after, int limit);

    /** 查询账号在指定商铺上的授权状态对应的商铺。 */
    Optional<AuthorizedShopVO> find(long accountId, long shopAccountId, ShopMembershipStatusEnum status);

    /** 原子地将该账号的待确认授权转为有效。 */
    boolean confirm(long accountId, long shopAccountId);
}
