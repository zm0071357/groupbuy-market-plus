package groupbuy.market.plus.domain.activity.adapter.port;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.VerifiedActivitySkuVO;

/** 从商城商品服务核实当前店铺的可售商品。 */
public interface ActivitySkuVerificationPort {

    /** 商品在当前店铺不可售时返回空，复核状态无法确认时返回可重试的业务错误。 */
    VerifiedActivitySkuVO verifySellableSku(ActivityOwnerVO owner, String goodsId);
}
