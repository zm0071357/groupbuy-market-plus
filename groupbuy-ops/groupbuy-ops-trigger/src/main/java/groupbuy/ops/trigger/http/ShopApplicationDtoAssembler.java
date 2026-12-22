package groupbuy.ops.trigger.http;

import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.domain.shop.onboarding.model.entity.ShopOnboardingApplicationEntity;

/** 统一映射运营和所属商城可见的申请资料。 */
final class ShopApplicationDtoAssembler {
    private ShopApplicationDtoAssembler() {
    }

    /** 从领域申请组装响应，审核历史和首次提交指纹仅留在内部。 */
    static ApplicationResponseDTO application(ShopOnboardingApplicationEntity entity) {
        var details = entity.getDetails();
        return new ApplicationResponseDTO(entity.getApplicationId(), entity.getMallId(), entity.getExternalShopId(),
                details.shopName(), details.phone(), details.email(), entity.getStatus().name(), entity.getVersion(),
                entity.getRejectionReason(), entity.getShopAccountId(), entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
