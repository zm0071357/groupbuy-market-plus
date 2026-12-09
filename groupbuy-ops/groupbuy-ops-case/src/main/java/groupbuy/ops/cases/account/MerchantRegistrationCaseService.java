package groupbuy.ops.cases.account;

import groupbuy.ops.cases.IMerchantRegistrationCaseService;
import groupbuy.ops.domain.account.adapter.repository.IMerchantAccountRepository;
import groupbuy.ops.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.service.MerchantUsernamePolicy;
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
