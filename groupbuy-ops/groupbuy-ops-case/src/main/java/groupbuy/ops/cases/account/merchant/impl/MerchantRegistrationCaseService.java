package groupbuy.ops.cases.account.merchant.impl;

import groupbuy.ops.cases.account.merchant.IMerchantRegistrationCaseService;
import groupbuy.ops.domain.account.merchant.adapter.repository.IMerchantAccountRepository;
import groupbuy.ops.domain.account.merchant.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.service.MerchantUsernamePolicy;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

/** 编排商城开发者注册并在账号及全局登录标识提交后返回。 */
@MerchantFeatureComponent
@Service
public class MerchantRegistrationCaseService implements IMerchantRegistrationCaseService {

    @Resource
    private IMerchantAccountRepository accounts;
    @Resource
    private MerchantUsernamePolicy usernames;

    @Override
    public MerchantAccountEntity registerMallDeveloper(String normalizedEmail, String passwordHash) {
        return accounts.registerEnabled(normalizedEmail, passwordHash, AccountRoleEnum.MALL_DEVELOPER,
                usernames::reserve);
    }
}
