package groupbuy.ops.domain.account.merchant.adapter.repository;

import groupbuy.ops.domain.account.merchant.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;

import java.util.Optional;
import java.util.function.Predicate;

/** 提供商家账号查询与写入。 */
public interface IMerchantAccountRepository {
    Optional<MerchantAccountEntity> findByEmail(String normalizedEmail);

    Optional<MerchantAccountEntity> findById(long accountId);

    /** 查询已验证邮箱是否归属于指定商家账号。 */
    boolean isVerifiedEmailOwner(long accountId, String normalizedEmail);

    /** 在独立事务中提交启用账号、全局用户名和已验证邮箱。 */
    MerchantAccountEntity registerEnabled(String normalizedEmail, String passwordHash, AccountRoleEnum role,
                                          UsernameAllocation usernameAllocation);

    /** 在注册事务内选出一个成功登记的用户名，否则抛出异常以回滚注册。 */
    @FunctionalInterface
    interface UsernameAllocation {

        /** 传入一次用户名登记操作，登记成功返回 true，发生冲突返回 false。 */
        String reserve(Predicate<String> tryReserve);
    }
}
