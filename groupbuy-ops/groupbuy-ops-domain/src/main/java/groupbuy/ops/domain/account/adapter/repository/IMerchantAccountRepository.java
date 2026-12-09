package groupbuy.ops.domain.account.adapter.repository;

import groupbuy.ops.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.model.valobj.AccountRoleEnum;

import java.util.Optional;

/** 提供商家账号查询与写入。 */
public interface IMerchantAccountRepository {
    Optional<MerchantAccountEntity> findByEmail(String normalizedEmail);

    Optional<MerchantAccountEntity> findById(long accountId);

    /** 写入一个启用的商家账号并返回账号编号，由存储保证规范化邮箱唯一。 */
    long insertEnabled(String normalizedEmail, String passwordHash, AccountRoleEnum role);
}
