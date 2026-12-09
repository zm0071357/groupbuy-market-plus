package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.domain.account.adapter.repository.IMerchantAccountRepository;
import groupbuy.ops.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.model.valobj.AccountRoleEnum;
import groupbuy.ops.infrastructure.dao.IMerchantAccountDao;
import groupbuy.ops.infrastructure.dao.po.MerchantAccountPO;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** 持久化商家账号并转换领域模型。 */
@MerchantFeatureComponent
@Repository("merchantAccountRepositoryImpl")
public class MerchantAccountRepository implements IMerchantAccountRepository {

    @Resource
    private IMerchantAccountDao dao;

    @Override
    public Optional<MerchantAccountEntity> findByEmail(String normalizedEmail) {
        return Optional.ofNullable(dao.selectByEmail(normalizedEmail)).map(MerchantAccountRepository::domainAccount);
    }

    @Override
    public Optional<MerchantAccountEntity> findById(long accountId) {
        return Optional.ofNullable(dao.selectById(accountId)).map(MerchantAccountRepository::domainAccount);
    }

    @Override
    public long insertEnabled(String normalizedEmail, String passwordHash, AccountRoleEnum role) {
        var row = new MerchantAccountPO(null, normalizedEmail, passwordHash, role.name(), true, null);
        try {
            if (dao.insert(row) != 1 || row.getId() == null) {
                throw new MerchantException(MerchantErrorCodeEnum.INTERNAL_ERROR);
            }
        } catch (DuplicateKeyException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.ACCOUNT_EXISTS);
        }
        return row.getId();
    }

    private static MerchantAccountEntity domainAccount(MerchantAccountPO account) {
        return new MerchantAccountEntity(account.getId(), account.getEmail(), account.getPasswordHash(),
                AccountRoleEnum.valueOf(account.getRole()), account.isEnabled(), account.getUsername());
    }
}
