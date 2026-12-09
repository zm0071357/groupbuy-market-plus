package groupbuy.merchant.domain.onboarding.model.valobj;

/** 商城入驻需要提交的资料。 */
public record ApplicationDetailsVO(String name, String callbackUrl, String contactName, String contactInfo) {
}
