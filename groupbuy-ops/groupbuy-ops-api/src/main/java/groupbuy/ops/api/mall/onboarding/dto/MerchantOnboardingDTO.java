package groupbuy.ops.api.mall.onboarding.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** 商家平台商城入驻 HTTP 接口的数据契约。 */
public final class MerchantOnboardingDTO {

    private static final String MALL_NAME = "商城名称不能为空且长度不能超过 100";
    private static final String LEGAL_ENTITY = "商城主体不能为空且长度不能超过 200";
    private static final String WEBSITE = "商城站点不能为空且长度不能超过 2048";
    private static final String CONTACT_NAME = "联系人不能为空且长度不能超过 100";
    private static final String CONTACT_INFO = "联系方式不能为空且长度不能超过 200";
    private static final String VERSION = "缺少有效的申请资料版本";

    private MerchantOnboardingDTO() {
    }

    /** 首次提交的完整资料，文本字段按去掉首尾空白后的长度校验。 */
    public record ApplicationRequestDTO(
            @NotNull(message = MALL_NAME) @Size(min = 1, max = 100, message = MALL_NAME) String name,
            @NotNull(message = LEGAL_ENTITY) @Size(min = 1, max = 200, message = LEGAL_ENTITY) String legalEntity,
            @NotNull(message = WEBSITE) @Size(min = 1, max = 2048, message = WEBSITE) String website,
            @NotNull(message = CONTACT_NAME) @Size(min = 1, max = 100, message = CONTACT_NAME) String contactName,
            @NotNull(message = CONTACT_INFO) @Size(min = 1, max = 200, message = CONTACT_INFO) String contactInfo) {
        public ApplicationRequestDTO {
            name = strip(name);
            legalEntity = strip(legalEntity);
            website = strip(website);
            contactName = strip(contactName);
            contactInfo = strip(contactInfo);
        }
    }

    /** 驳回后基于申请详情版本补交的完整资料。 */
    public record ResubmitRequestDTO(
            @NotNull(message = MALL_NAME) @Size(min = 1, max = 100, message = MALL_NAME) String name,
            @NotNull(message = LEGAL_ENTITY) @Size(min = 1, max = 200, message = LEGAL_ENTITY) String legalEntity,
            @NotNull(message = WEBSITE) @Size(min = 1, max = 2048, message = WEBSITE) String website,
            @NotNull(message = CONTACT_NAME) @Size(min = 1, max = 100, message = CONTACT_NAME) String contactName,
            @NotNull(message = CONTACT_INFO) @Size(min = 1, max = 200, message = CONTACT_INFO) String contactInfo,
            @NotNull(message = VERSION) @PositiveOrZero(message = VERSION) Long version) {
        public ResubmitRequestDTO {
            name = strip(name);
            legalEntity = strip(legalEntity);
            website = strip(website);
            contactName = strip(contactName);
            contactInfo = strip(contactInfo);
        }
    }

    /** 申请人可见的申请资料和进度，历史申请的经营主体及站点可为空。 */
    public record ApplicationResponseDTO(long id, String mallId, String name, String legalEntity, String website,
                                         String contactName, String contactInfo, String status, String rejectionReason,
                                         boolean openingPending, String createdAt, String updatedAt, long version) {
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
