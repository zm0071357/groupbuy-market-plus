package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity.AccountType;
import groupbuy.ops.domain.identity.adapter.repository.PlatformLoginRepository;
import groupbuy.ops.infrastructure.dao.PlatformLoginDao;
import groupbuy.ops.infrastructure.dao.po.PlatformLoginPO;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** 使用数据库唯一索引协调不同账号空间的登录标识分配。 */
@Repository
public class PlatformLoginRepositoryImpl implements PlatformLoginRepository {

    @Resource
    private PlatformLoginDao dao;

    @Override
    public Optional<PlatformLoginIdentity> findByUsername(String username) {
        return Optional.ofNullable(dao.findByUsername(username)).map(PlatformLoginRepositoryImpl::toDomain);
    }

    @Override
    public Optional<PlatformLoginIdentity> findByEmail(String email) {
        return Optional.ofNullable(dao.findByEmail(email)).map(PlatformLoginRepositoryImpl::toDomain);
    }

    @Override
    public Optional<PlatformLoginIdentity> findByAccount(AccountType type, long id) {
        return Optional.ofNullable(dao.findByAccount(type.name(), id)).map(PlatformLoginRepositoryImpl::toDomain);
    }

    @Override
    public boolean reserveUsername(AccountType type, long id, String username) {
        try {
            return dao.reserveUsername(type.name(), id, username) == 1;
        } catch (DuplicateKeyException collision) {
            return false;
        }
    }

    @Override
    public boolean verifyMerchantEmail(long id, String email) {
        try {
            return dao.verifyMerchantEmail(id, email) == 1;
        } catch (DuplicateKeyException taken) {
            return false;
        }
    }

    @Override
    public boolean bindOperatorEmail(long id, long authVersion, String email) {
        try {
            return dao.bindOperatorEmail(id, authVersion, email) == 1;
        } catch (DuplicateKeyException taken) {
            return false;
        }
    }

    private static PlatformLoginIdentity toDomain(PlatformLoginPO row) {
        return new PlatformLoginIdentity(AccountType.valueOf(row.accountType()), row.accountId(), row.username(),
                row.verifiedEmail());
    }
}
