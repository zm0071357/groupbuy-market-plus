package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.domain.account.adapter.repository.MerchantAccountRepository;
import groupbuy.ops.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.model.valobj.AccountRole;
import groupbuy.ops.infrastructure.dao.IMerchantAccountDao;
import groupbuy.ops.infrastructure.dao.po.MerchantAccountPO;
import groupbuy.ops.types.MerchantError;
import groupbuy.ops.types.MerchantException;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** 持久化商家账号并转换领域模型。 */
@MerchantFeatureComponent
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
    public long insertEnabled(String normalizedEmail, String passwordHash, AccountRole role) {
        var row = new MerchantAccountPO(null, normalizedEmail, passwordHash, role.name(), true, null);
        try {
            if (dao.insert(row) != 1 || row.getId() == null) {
                throw new MerchantException(MerchantError.INTERNAL_ERROR);
            }
        } catch (DuplicateKeyException failure) {
            throw new MerchantException(MerchantError.ACCOUNT_EXISTS);
        }
        return row.getId();
    }

    private static MerchantAccountEntity domainAccount(MerchantAccountPO account) {
        return new MerchantAccountEntity(account.getId(), account.getEmail(), account.getPasswordHash(),
                AccountRole.valueOf(account.getRole()), account.isEnabled(), account.getUsername());
    }
}
