package groupbuy.merchant.domain.onboarding.model.valobj;

/** 商城申请人可查看的申请资料及当前进度。 */
public record ApplicationProgressVO(long id, String mallId, String name, String callbackUrl, String contactName,
                                    String contactInfo, String status, String rejectionReason, boolean openingPending,
                                    String createdAt, String updatedAt, long version) {
}
