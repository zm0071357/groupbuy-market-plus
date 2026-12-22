package groupbuy.ops.cases.shop.onboarding;

import groupbuy.ops.domain.account.merchant.service.AccountPolicy;
import groupbuy.ops.domain.account.merchant.service.MerchantUsernamePolicy;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopContactEnrollmentPort;
import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopContactRepository;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

/** 开户审核通过时写入一个联系人及其商铺的授权。 */
@Service
public class ShopContactEnrollmentCaseService implements IShopContactEnrollmentPort {

    @Resource
    private IShopContactRepository contacts;
    @Resource
    private MerchantUsernamePolicy usernames;

    @Override
    public void prepareAccess(long shopAccountId, String email) {
        contacts.prepareMembership(shopAccountId, AccountPolicy.normalizeEmail(email), usernames::reserve);
    }
}
