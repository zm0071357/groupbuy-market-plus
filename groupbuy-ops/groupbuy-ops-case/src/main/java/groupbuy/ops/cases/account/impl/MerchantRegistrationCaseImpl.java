package groupbuy.ops.cases.account.impl;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.cases.account.IMerchantRegistrationCase;
import groupbuy.ops.domain.account.adapter.repository.MerchantAccountRepository;
import groupbuy.ops.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.model.valobj.AccountRole;
import groupbuy.ops.domain.account.service.MerchantUsernameGenerator;
import groupbuy.ops.types.MerchantError;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.domain.identity.adapter.repository.PlatformLoginRepository;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity.AccountType;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 在同一事务写入商城开发者账号、全局用户名和已验证邮箱。 */
@MerchantFeatureComponent
@Service
public class MerchantRegistrationCaseImpl implements IMerchantRegistrationCase {

    private static final int MAX_USERNAME_ATTEMPTS = 32;

    @Resource
    private MerchantAccountRepository accounts;
    @Resource
    private PlatformLoginRepository identities;
    @Resource
    private MerchantUsernameGenerator usernames;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MerchantAccountEntity registerMallDeveloper(String normalizedEmail, String passwordHash) {
        AccountRole role = AccountRole.MALL_DEVELOPER;
        long accountId = accounts.insertEnabled(normalizedEmail, passwordHash, role);
        for (int attempt = 0; attempt < MAX_USERNAME_ATTEMPTS; attempt++) {
            String username = usernames.next();
            if (!identities.reserveUsername(AccountType.MERCHANT, accountId, username)) {
                continue;
            }
            if (!identities.verifyMerchantEmail(accountId, normalizedEmail)) {
                throw new MerchantException(MerchantError.ACCOUNT_EXISTS);
            }
            return new MerchantAccountEntity(accountId, normalizedEmail, passwordHash, role, true, username);
        }
        throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
    }
}
