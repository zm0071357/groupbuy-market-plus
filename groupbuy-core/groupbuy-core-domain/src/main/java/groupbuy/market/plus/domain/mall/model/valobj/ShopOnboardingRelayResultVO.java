package groupbuy.market.plus.domain.mall.model.valobj;

/** 开放平台申请处理结果及对商城可见的详情。 */
public record ShopOnboardingRelayResultVO(int status, String code, String info, ApplicationVO application) {

    /** 供核心开放入口返回的申请视图。 */
    public record ApplicationVO(long applicationId, String mallId, String externalShopId, String shopName, String phone,
                                String email, String status, long version, String rejectionReason, Long shopAccountId,
                                String createdAt, String updatedAt) {
    }
}
