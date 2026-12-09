package groupbuy.merchant.infrastructure.adapter.repository;

import groupbuy.merchant.domain.account.adapter.repository.MerchantAccountRepository;
import groupbuy.merchant.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.merchant.domain.account.model.valobj.AccountRole;
import groupbuy.merchant.infrastructure.dao.IMerchantAccountDao;
import groupbuy.merchant.infrastructure.dao.po.MerchantAccountPO;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** 持久化商家平台账号，并在返回前独立提交注册写入。 */
@Repository
public class MerchantAccountRepositoryImpl implements MerchantAccountRepository {

    @Resource
    private IMerchantAccountDao dao;

    @Override
    public Optional<MerchantAccountEntity> findByEmail(String normalizedEmail) {
        return Optional.ofNullable(dao.selectByEmail(normalizedEmail)).map(MerchantAccountRepositoryImpl::domainAccount);
    }

    @Override
    public Optional<MerchantAccountEntity> findById(long accountId) {
        return Optional.ofNullable(dao.selectById(accountId)).map(MerchantAccountRepositoryImpl::domainAccount);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MerchantAccountEntity registerMallDeveloper(String normalizedEmail, String passwordHash) {
        var row = new MerchantAccountPO(null, normalizedEmail, passwordHash, AccountRole.MALL_DEVELOPER.name(), true);
        try {
            if (dao.insert(row) != 1 || row.getId() == null) {
                throw new MerchantException(MerchantError.INTERNAL_ERROR);
            }
        } catch (DuplicateKeyException failure) {
            throw new MerchantException(MerchantError.ACCOUNT_EXISTS);
        }
        return domainAccount(row);
    }

    private static MerchantAccountEntity domainAccount(MerchantAccountPO account) {
        return new MerchantAccountEntity(account.getId(), account.getEmail(), account.getPasswordHash(),
                AccountRole.valueOf(account.getRole()), account.isEnabled());
    }
}
