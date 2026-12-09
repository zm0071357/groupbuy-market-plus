package groupbuy.merchant.cases.account;

import groupbuy.merchant.domain.account.model.entity.MerchantAccountEntity;

/** 提交新的商城开发者账号及全局登录标识。 */
public interface IMerchantRegistrationCase {

    /** 保存已验证邮箱对应的账号和用户名，提交后返回账号。 */
    MerchantAccountEntity registerMallDeveloper(String normalizedEmail, String passwordHash);
}
