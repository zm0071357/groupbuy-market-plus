package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO;
import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.domain.account.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.infrastructure.dao.IPlatformLoginDao;
import groupbuy.ops.infrastructure.dao.po.PlatformLoginPO;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** 使用数据库唯一索引协调不同账号空间的登录标识分配。 */
@Repository("platformLoginRepositoryImpl")
public class PlatformLoginRepository implements IPlatformLoginRepository {

    @Resource
    private IPlatformLoginDao dao;

    @Override
    public Optional<PlatformLoginIdentityVO> findByUsername(String username) {
        return Optional.ofNullable(dao.findByUsername(username)).map(PlatformLoginRepository::toDomain);
    }

    @Override
    public Optional<PlatformLoginIdentityVO> findByEmail(String email) {
        return Optional.ofNullable(dao.findByEmail(email)).map(PlatformLoginRepository::toDomain);
    }

    @Override
    public Optional<PlatformLoginIdentityVO> findByClaimedEmail(String email) {
        return Optional.ofNullable(dao.findByClaimedEmail(email)).map(PlatformLoginRepository::toDomain);
    }

    @Override
    public Optional<PlatformLoginIdentityVO> findByAccount(AccountTypeEnum type, long id) {
        return Optional.ofNullable(dao.findByAccount(type.name(), id)).map(PlatformLoginRepository::toDomain);
    }

    @Override
    public boolean reserveUsername(AccountTypeEnum type, long id, String username) {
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

    private static PlatformLoginIdentityVO toDomain(PlatformLoginPO row) {
        return new PlatformLoginIdentityVO(AccountTypeEnum.valueOf(row.accountType()), row.accountId(), row.username(),
                row.verifiedEmail());
    }
}
