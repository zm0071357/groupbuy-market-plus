package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.merchant.adapter.repository.IMerchantAccountRepository.UsernameAllocation;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopContactRepository;
import groupbuy.ops.domain.shop.onboarding.model.valobj.AuthorizedShopVO;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopMembershipStatusEnum;
import groupbuy.ops.infrastructure.dao.IMerchantAccountDao;
import groupbuy.ops.infrastructure.dao.IPlatformLoginDao;
import groupbuy.ops.infrastructure.dao.IShopMembershipDao;
import groupbuy.ops.infrastructure.dao.po.MerchantAccountPO;
import groupbuy.ops.infrastructure.dao.po.ShopMembershipPO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum.MERCHANT;

/** 保持开户联系人、全局身份和商铺授权之间的事务一致性。 */
@Repository
public class ShopContactRepository implements IShopContactRepository {

    @Resource
    private IMerchantAccountDao accounts;
    @Resource
    private IPlatformLoginDao identities;
    @Resource
    private IShopMembershipDao memberships;

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void prepareMembership(long shopAccountId, String email, UsernameAllocation usernames) {
        accounts.ensureShopContact(email);
        MerchantAccountPO account = accounts.selectByEmailForUpdate(email);
        if (account == null) {
            throw new IllegalStateException("未能取得联系邮箱对应的商家账号");
        }
        long accountId = account.getId();
        // 审核事务按 READ_COMMITTED 读取最新身份，账号独占锁保护同邮箱的并发开户和激活。
        var identity = identities.findByAccount(MERCHANT.name(), accountId);
        ShopMembershipStatusEnum status;
        if (pendingActivation(account)) {
            if (identity == null) {
                usernames.reserve(candidate -> reservePendingIdentity(accountId, email, candidate));
            } else if (identity.verifiedEmail() != null || !holdsEmailClaim(accountId, email)) {
                throw emailConflict();
            }
            status = ShopMembershipStatusEnum.PENDING_ACTIVATION;
        } else {
            if (identity == null || !email.equals(identity.verifiedEmail()) || !account.isEnabled()
                    || account.getPasswordHash() == null) {
                throw emailConflict();
            }
            status = ShopMembershipStatusEnum.PENDING_CONFIRMATION;
        }
        if (memberships.insert(shopAccountId, accountId, status.name()) != 1) {
            throw new IllegalStateException("未能登记商铺联系人授权");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean activate(long accountId, String email, String passwordHash) {
        if (accounts.activateShopContact(accountId, email, passwordHash) != 1) {
            return false;
        }
        if (identities.verifyShopContactEmail(accountId, email) != 1) {
            throw new MerchantException(MerchantErrorCodeEnum.UNAUTHENTICATED);
        }
        memberships.activateInitial(accountId);
        return true;
    }

    @Override
    public boolean hasPendingConfirmation(long accountId) {
        return memberships.hasPendingConfirmation(accountId);
    }

    @Override
    public List<AuthorizedShopVO> list(long accountId, ShopMembershipStatusEnum status, long after, int limit) {
        return memberships.list(accountId, status.name(), after, limit).stream().map(ShopContactRepository::toDomain).toList();
    }

    @Override
    public Optional<AuthorizedShopVO> find(long accountId, long shopAccountId, ShopMembershipStatusEnum status) {
        return Optional.ofNullable(memberships.find(accountId, shopAccountId, status.name()))
                .map(ShopContactRepository::toDomain);
    }

    @Override
    public boolean confirm(long accountId, long shopAccountId) {
        return memberships.confirm(accountId, shopAccountId) == 1;
    }

    private boolean holdsEmailClaim(long accountId, String email) {
        var identity = identities.findByClaimedEmail(email);
        return identity != null && MERCHANT.name().equals(identity.accountType()) && identity.accountId() == accountId;
    }

    private static AuthorizedShopVO toDomain(ShopMembershipPO shop) {
        return new AuthorizedShopVO(shop.shopAccountId(), shop.mallId(), shop.externalShopId(), shop.shopName());
    }

    private boolean reservePendingIdentity(long accountId, String email, String username) {
        try {
            return identities.reserveShopContact(accountId, username, email) == 1;
        } catch (DuplicateKeyException collision) {
            // 用户名相撞可重新分配。邮箱与运营绑定相撞时，整个开户事务回滚。
            if (identities.findByClaimedEmail(email) != null) {
                throw emailConflict();
            }
            return false;
        }
    }

    private static boolean pendingActivation(MerchantAccountPO account) {
        return !account.isEnabled() && account.getPasswordHash() == null && AccountRoleEnum.MERCHANT.name().equals(account.getRole());
    }

    private static OpsException emailConflict() {
        return new OpsException(OpsErrorCodeEnum.CONFLICT, "联系邮箱已有其他归属或账号状态异常，请核实后重试");
    }
}
