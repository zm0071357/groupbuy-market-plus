package groupbuy.ops.cases.account.merchant;

import groupbuy.ops.domain.account.merchant.model.entity.MerchantAccountEntity;

/** 提交新的商城开发者账号及全局登录标识。 */
public interface IMerchantRegistrationCaseService {

    /** 保存已验证邮箱对应的账号和用户名，提交后返回账号。 */
    MerchantAccountEntity registerMallDeveloper(String normalizedEmail, String passwordHash);
}
