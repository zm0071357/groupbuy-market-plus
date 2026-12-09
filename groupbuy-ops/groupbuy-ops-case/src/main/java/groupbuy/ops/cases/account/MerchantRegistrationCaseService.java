package groupbuy.ops.cases.account;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.cases.IMerchantRegistrationCaseService;
import groupbuy.ops.domain.account.adapter.repository.IMerchantAccountRepository;
import groupbuy.ops.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.service.MerchantUsernameGenerator;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.domain.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 在同一事务写入商城开发者账号、全局用户名和已验证邮箱。 */
@MerchantFeatureComponent
@Service
public class MerchantRegistrationCaseService implements IMerchantRegistrationCaseService {

    private static final int MAX_USERNAME_ATTEMPTS = 32;

    @Resource
    private IMerchantAccountRepository accounts;
    @Resource
    private IPlatformLoginRepository identities;
    @Resource
    private MerchantUsernameGenerator usernames;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MerchantAccountEntity registerMallDeveloper(String normalizedEmail, String passwordHash) {
        AccountRoleEnum role = AccountRoleEnum.MALL_DEVELOPER;
        long accountId = accounts.insertEnabled(normalizedEmail, passwordHash, role);
        for (int attempt = 0; attempt < MAX_USERNAME_ATTEMPTS; attempt++) {
            String username = usernames.next();
            if (!identities.reserveUsername(AccountTypeEnum.MERCHANT, accountId, username)) {
                continue;
            }
            if (!identities.verifyMerchantEmail(accountId, normalizedEmail)) {
                throw new MerchantException(MerchantErrorCodeEnum.ACCOUNT_EXISTS);
            }
            return new MerchantAccountEntity(accountId, normalizedEmail, passwordHash, role, true, username);
        }
        throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
    }
}
