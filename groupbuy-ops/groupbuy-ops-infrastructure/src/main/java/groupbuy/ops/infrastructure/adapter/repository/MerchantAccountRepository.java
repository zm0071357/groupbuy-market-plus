package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.merchant.adapter.repository.IMerchantAccountRepository;
import groupbuy.ops.domain.account.merchant.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.infrastructure.dao.IMerchantAccountDao;
import groupbuy.ops.infrastructure.dao.IPlatformLoginDao;
import groupbuy.ops.infrastructure.dao.po.MerchantAccountPO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** 持久化商家账号并转换领域模型。 */
@MerchantFeatureComponent
@Repository("merchantAccountRepositoryImpl")
public class MerchantAccountRepository implements IMerchantAccountRepository {

    @Resource
    private IMerchantAccountDao dao;

    @Resource
    private IPlatformLoginDao platformLoginDao;

    @Override
    public Optional<MerchantAccountEntity> findByEmail(String normalizedEmail) {
        return Optional.ofNullable(dao.selectByEmail(normalizedEmail)).map(MerchantAccountRepository::domainAccount);
    }

    @Override
    public Optional<MerchantAccountEntity> findById(long accountId) {
        return Optional.ofNullable(dao.selectById(accountId)).map(MerchantAccountRepository::domainAccount);
    }

    /** 按商家账号编号及全局邮箱索引确认归属。 */
    @Override
    public boolean isVerifiedEmailOwner(long accountId, String normalizedEmail) {
        var row = platformLoginDao.findByEmail(normalizedEmail);
        return row != null && AccountTypeEnum.MERCHANT.name().equals(row.accountType()) && row.accountId() == accountId;
    }

    /** 保证账号、用户名与邮箱同时可见，任一步失败时回滚整个注册。 */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public MerchantAccountEntity registerEnabled(String normalizedEmail, String passwordHash, AccountRoleEnum role,
                                                 UsernameAllocation usernameAllocation) {
        long accountId = insertEnabled(normalizedEmail, passwordHash, role);
        String username = usernameAllocation.reserve(candidate -> reserveUsername(accountId, candidate));
        verifyEmail(accountId, normalizedEmail);
        return MerchantAccountEntity.builder()
                .id(accountId)
                .email(normalizedEmail)
                .passwordHash(passwordHash)
                .role(role)
                .enabled(true)
                .username(username)
                .build();
    }

    private long insertEnabled(String normalizedEmail, String passwordHash, AccountRoleEnum role) {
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

    private boolean reserveUsername(long accountId, String username) {
        try {
            return platformLoginDao.reserveUsername(AccountTypeEnum.MERCHANT.name(), accountId, username) == 1;
        } catch (DuplicateKeyException collision) {
            // 继续使用同一个账号编号，尝试下一个全局用户名。
            return false;
        }
    }

    private void verifyEmail(long accountId, String normalizedEmail) {
        try {
            if (platformLoginDao.verifyMerchantEmail(accountId, normalizedEmail) != 1) {
                throw new MerchantException(MerchantErrorCodeEnum.ACCOUNT_EXISTS);
            }
        } catch (DuplicateKeyException collision) {
            throw new MerchantException(MerchantErrorCodeEnum.ACCOUNT_EXISTS);
        }
    }

    private static MerchantAccountEntity domainAccount(MerchantAccountPO account) {
        return MerchantAccountEntity.builder()
                .id(account.getId())
                .email(account.getEmail())
                .passwordHash(account.getPasswordHash())
                .role(AccountRoleEnum.valueOf(account.getRole()))
                .enabled(account.isEnabled())
                .username(account.getUsername())
                .build();
    }
}
