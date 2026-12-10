package groupbuy.ops.infrastructure.dao.po;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** 商铺经营账号的插入入参，接收数据库生成的账号编号。 */
@Getter
public final class ShopAccountPO {
    @Setter private Long id;
    private final String mallId;
    private final String externalShopId;
    private final String shopName;
    private final Instant openedAt;

    /** 以申请资料中的商城和店铺标识创建经营账号。 */
    public ShopAccountPO(String mallId, String externalShopId, String shopName, Instant openedAt) {
        this.mallId = mallId;
        this.externalShopId = externalShopId;
        this.shopName = shopName;
        this.openedAt = openedAt;
    }
}
