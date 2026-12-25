package groupbuy.ops.domain.account.merchant.service.impl;

import groupbuy.ops.domain.account.merchant.adapter.port.IMerchantPasswordPort;
import groupbuy.ops.domain.account.merchant.adapter.repository.IMerchantAccountRepository;
import groupbuy.ops.domain.account.merchant.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.account.merchant.service.AccountPolicy;
import groupbuy.ops.domain.account.merchant.service.IMerchantAuthenticationService;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

/** 统一判断商家账号的凭据有效性、启用状态及通知重发资格。 */
@MerchantFeatureComponent
@Service
public class MerchantAuthenticationService implements IMerchantAuthenticationService {

    @Resource
    private IMerchantAccountRepository accounts;

    @Resource
    private IMerchantPasswordPort passwords;

    @Override
    public MerchantIdentityVO authenticateByEmail(String emailInput, String password) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        return authenticate(accounts.findByEmail(email).orElse(null), password);
    }

    @Override
    public MerchantIdentityVO authenticateByAccountId(long accountId, String password) {
        return authenticate(accounts.findById(accountId).orElse(null), password);
    }

    @Override
    public MerchantIdentityVO authenticateVerifiedEmail(long accountId) {
        return requireEnabledAccount(accountId, MerchantErrorCodeEnum.INVALID_CREDENTIALS);
    }

    @Override
    public MerchantIdentityVO requireActiveSessionAccount(long accountId) {
        return requireEnabledAccount(accountId, MerchantErrorCodeEnum.UNAUTHENTICATED);
    }

    @Override
    public MerchantIdentityVO requireRegistrationNoticeRecipient(String emailInput, String password) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        MerchantIdentityVO identity = authenticate(accounts.findByEmail(email).orElse(null), password);
        if (!identity.role().canApplyForMallOnboarding() || identity.username() == null
                || !accounts.isVerifiedEmailOwner(identity.accountId(), email)) {
            throw new MerchantException(MerchantErrorCodeEnum.FORBIDDEN);
        }
        return identity;
    }

    private MerchantIdentityVO authenticate(MerchantAccountEntity account, String password) {
        if (!AccountPolicy.acceptsLoginPassword(password)) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_CREDENTIALS);
        }
        // 未找到账号时也让密码端口执行等价的哈希验证。
        boolean matches = passwords.matches(password, account == null ? null : account.passwordHash());
        if (!matches || account == null || !account.canAuthenticate()) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_CREDENTIALS);
        }
        return account.identity();
    }

    private MerchantIdentityVO requireEnabledAccount(long accountId, MerchantErrorCodeEnum error) {
        return accounts.findById(accountId).filter(MerchantAccountEntity::canAuthenticate).map(MerchantAccountEntity::identity)
                .orElseThrow(() -> new MerchantException(error));
    }
}
