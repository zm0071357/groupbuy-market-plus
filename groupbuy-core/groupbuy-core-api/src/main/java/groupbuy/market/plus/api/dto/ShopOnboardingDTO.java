package groupbuy.market.plus.api.dto;

/** 商城提交商铺入驻和对账使用的开放接口协议。 */
public final class ShopOnboardingDTO {

    private ShopOnboardingDTO() {
    }

    /** 当前商城旗下商铺的首次入驻资料。 */
    public record SubmitRequestDTO(String externalShopId, String shopName, String phone, String email) {
    }

    /** 驳回后修改商铺联系资料，沿用原申请。 */
    public record ResubmitRequestDTO(String shopName, String phone, String email, Long version) {
    }

    /** 商城后台展示、补交和对账所需的申请视图。 */
    public record ApplicationResponseDTO(long applicationId, String mallId, String externalShopId, String shopName,
                                         String phone, String email, String status, long version, String rejectionReason,
                                         Long shopAccountId, String createdAt, String updatedAt) {
    }
}
