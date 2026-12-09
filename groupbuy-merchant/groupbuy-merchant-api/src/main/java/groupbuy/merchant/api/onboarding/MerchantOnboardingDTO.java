package groupbuy.merchant.api.onboarding;

/** 商家平台商城入驻 HTTP 接口的数据契约。 */
public final class MerchantOnboardingDTO {

    private MerchantOnboardingDTO() {
    }

    /** 首次提交的完整资料。 */
    public record ApplicationRequestDTO(String name, String callbackUrl, String contactName, String contactInfo) {
    }

    /** 驳回后基于申请详情版本补交的完整资料。 */
    public record ResubmitRequestDTO(String name, String callbackUrl, String contactName, String contactInfo,
                                     Long version) {
    }

    /** 待开通申请的新回调地址。 */
    public record CallbackRequestDTO(String callbackUrl, Long version) {
    }

    /** 申请人可见的申请资料和进度。 */
    public record ApplicationResponseDTO(long id, String mallId, String name, String callbackUrl, String contactName,
                                         String contactInfo, String status, String rejectionReason,
                                         boolean openingPending, String createdAt, String updatedAt, long version) {
    }
}
