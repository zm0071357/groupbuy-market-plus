package groupbuy.ops.api.shop.onboarding.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 商铺工作区与店铺授权确认的 HTTP 数据契约。 */
public final class ShopMembershipDTO {

    private ShopMembershipDTO() {
    }

    /** 当前账号可以查看的商城及其商铺经营关系。 */
    public record ShopResponseDTO(String shopAccountId, String mallId, String externalShopId, String shopName) {
    }

    /** 一页商铺及下一页游标，游标为空时已到末页。 */
    public record ShopsResponseDTO(List<ShopResponseDTO> items, String nextAfter) {
    }

    /** 已经由邮箱验证码换得的短期授权确认凭证。 */
    public record AcceptShopRequestDTO(@NotBlank @Size(max = 200) String shopAccessToken) {
        @Override
        public String toString() {
            return "AcceptShopRequestDTO";
        }
    }
}
