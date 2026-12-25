package groupbuy.ops.domain.shop.onboarding.model.valobj;

import groupbuy.ops.domain.account.merchant.service.AccountPolicy;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

import java.util.regex.Pattern;

/** 商城提供的商铺资料，邮箱与统一登录使用相同的归一化规则。 */
public record ShopApplicationDetailsVO(String shopName, String phone, String email) {
    private static final Pattern PHONE = Pattern.compile("[+]?[0-9][0-9 ()-]{2,31}");

    /** 校验并清理商城提供的联系信息，拒绝含控制字符的商铺名称。 */
    public static ShopApplicationDetailsVO from(String shopName, String phone, String email) {
        if (shopName == null || shopName.isBlank() || shopName.length() > 120
                || shopName.codePoints().anyMatch(Character::isISOControl)) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请输入有效的商铺名称");
        }
        if (phone == null || phone.length() > 32 || !PHONE.matcher(phone.strip()).matches()
                || phone.chars().filter(ch -> ch >= '0' && ch <= '9').count() < 3) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请输入有效的联系电话");
        }
        try {
            return new ShopApplicationDetailsVO(shopName.strip(), phone.strip(), AccountPolicy.normalizeEmail(email));
        } catch (MerchantException invalidEmail) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, invalidEmail.getMessage());
        }
    }
}
