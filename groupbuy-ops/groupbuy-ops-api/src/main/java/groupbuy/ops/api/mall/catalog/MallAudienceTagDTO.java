package groupbuy.ops.api.mall.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 商城标签登记、展示与分页响应。 */
public final class MallAudienceTagDTO {
    private MallAudienceTagDTO() {}

    /** 登记商城系统中的稳定标签 ID。 */
    public record Create(@NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._:-]{0,63}") String tagId,
                         @NotBlank @Size(max = 256) String tagName, @NotNull Boolean enabled,
                         @NotNull Boolean availableToShops) {}

    /** 更新标签展示信息和可选状态。 */
    public record Update(@NotBlank @Size(max = 256) String tagName, @NotNull Boolean enabled,
                         @NotNull Boolean availableToShops) {}

    /** 标签定义以及商城和店铺使用状态。 */
    public record Tag(String tagId, String tagName, boolean enabled, boolean availableToShops) {}

    /** 标签列表在最后一页返回空游标。 */
    public record Page(List<Tag> items, String nextCursor) {}
}
