package groupbuy.merchant.domain.account.adapter.repository;

import groupbuy.merchant.domain.account.model.entity.MerchantAccountEntity;

import java.util.Optional;

/** 提供账号定位及商城开发者独立注册写入。 */
public interface MerchantAccountRepository {
    Optional<MerchantAccountEntity> findByEmail(String normalizedEmail);

    Optional<MerchantAccountEntity> findById(long accountId);

    /** 写入并提交商城开发者账号，由存储保证规范化邮箱唯一。 */
    MerchantAccountEntity registerMallDeveloper(String normalizedEmail, String passwordHash);
}
