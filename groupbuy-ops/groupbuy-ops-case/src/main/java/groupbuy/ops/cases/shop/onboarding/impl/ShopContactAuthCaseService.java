package groupbuy.ops.cases.shop.onboarding.impl;

import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.cases.shop.onboarding.IShopContactAuthCaseService;
import groupbuy.ops.domain.account.merchant.adapter.port.IMerchantPasswordPort;
import groupbuy.ops.domain.account.merchant.service.AccountPolicy;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopContactProofPort;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopContactProofPort.Purpose;
import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopContactRepository;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

/** 将已验证的邮箱用在商铺账号首次激活和授权确认。 */
@MerchantFeatureComponent
@Service
public class ShopContactAuthCaseService implements IShopContactAuthCaseService {

    @Resource
    private IShopContactProofPort proofs;
    @Resource
    private IShopContactRepository contacts;
    @Resource
    private IMerchantPasswordPort passwords;
    @Resource
    private IMerchantAuthCaseService auth;

    @Override
    public String issueActivation(long accountId, String verifiedEmail) {
        return proofs.issue(Purpose.ACTIVATION, accountId, verifiedEmail);
    }

    @Override
    public String issueConfirmationIfPending(long accountId, String verifiedEmail) {
        return contacts.hasPendingConfirmation(accountId)
                ? proofs.issue(Purpose.GRANT_CONFIRMATION, accountId, verifiedEmail) : null;
    }

    @Override
    public IMerchantAuthCaseService.AuthSession activate(String token, String password) {
        var proof = proofs.find(Purpose.ACTIVATION, token)
                .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.UNAUTHENTICATED));
        AccountPolicy.validateRegistrationPassword(password);
        // 持久化仅允许从待激活状态更新一次，因此已签发的激活凭证同时失效。
        if (!contacts.activate(proof.accountId(), proof.email(), passwords.hash(password))) {
            throw new MerchantException(MerchantErrorCodeEnum.UNAUTHENTICATED);
        }
        try {
            return auth.loginWithVerifiedEmail(proof.accountId());
        } catch (RuntimeException failure) {
            // 密码已提交，交由正常登录流程恢复，避免继续使用一次性的激活凭证。
            throw new MerchantException(MerchantErrorCodeEnum.ACCOUNT_CREATED, "密码已设置，请重新登录");
        }
    }
}
