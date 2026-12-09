package groupbuy.merchant.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** 商家平台商城入驻 HTTP 接口的数据契约。 */
public final class MerchantOnboardingDTO {

    private static final String MALL_NAME = "商城名称不能为空且长度不能超过 100";
    private static final String CALLBACK_URL = "回调地址不能为空且长度不能超过 2048";
    private static final String CONTACT_NAME = "联系人不能为空且长度不能超过 100";
    private static final String CONTACT_INFO = "联系方式不能为空且长度不能超过 200";
    private static final String VERSION = "缺少有效的申请资料版本";

    private MerchantOnboardingDTO() {
    }

    /** 首次提交的完整资料，文本字段按去掉首尾空白后的长度校验。 */
    public record ApplicationRequestDTO(
            @NotNull(message = MALL_NAME) @Size(min = 1, max = 100, message = MALL_NAME) String name,
            @NotNull(message = CALLBACK_URL) @Size(min = 1, max = 2048, message = CALLBACK_URL) String callbackUrl,
            @NotNull(message = CONTACT_NAME) @Size(min = 1, max = 100, message = CONTACT_NAME) String contactName,
            @NotNull(message = CONTACT_INFO) @Size(min = 1, max = 200, message = CONTACT_INFO) String contactInfo) {
        public ApplicationRequestDTO {
            name = strip(name);
            callbackUrl = strip(callbackUrl);
            contactName = strip(contactName);
            contactInfo = strip(contactInfo);
        }
    }

    /** 驳回后基于申请详情版本补交的完整资料。 */
    public record ResubmitRequestDTO(
            @NotNull(message = MALL_NAME) @Size(min = 1, max = 100, message = MALL_NAME) String name,
            @NotNull(message = CALLBACK_URL) @Size(min = 1, max = 2048, message = CALLBACK_URL) String callbackUrl,
            @NotNull(message = CONTACT_NAME) @Size(min = 1, max = 100, message = CONTACT_NAME) String contactName,
            @NotNull(message = CONTACT_INFO) @Size(min = 1, max = 200, message = CONTACT_INFO) String contactInfo,
            @NotNull(message = VERSION) @PositiveOrZero(message = VERSION) Long version) {
        public ResubmitRequestDTO {
            name = strip(name);
            callbackUrl = strip(callbackUrl);
            contactName = strip(contactName);
            contactInfo = strip(contactInfo);
        }
    }

    /** 待开通申请的新回调地址和该申请的当前版本。 */
    public record CallbackRequestDTO(
            @NotNull(message = CALLBACK_URL) @Size(min = 1, max = 2048, message = CALLBACK_URL) String callbackUrl,
            @NotNull(message = VERSION) @PositiveOrZero(message = VERSION) Long version) {
        public CallbackRequestDTO {
            callbackUrl = strip(callbackUrl);
        }
    }

    /** 申请人可见的申请资料和进度。 */
    public record ApplicationResponseDTO(long id, String mallId, String name, String callbackUrl, String contactName,
                                         String contactInfo, String status, String rejectionReason,
                                         boolean openingPending, String createdAt, String updatedAt, long version) {
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
