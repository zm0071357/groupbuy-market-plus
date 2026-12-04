package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.po.SCSkuActivity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SCSkuActivityDao {
    SCSkuActivity getSCSkuActivityByIdWithSC(SCSkuActivity scSkuActivityReq);

    /** 从商城商品匹配同一商家的活动映射。 */
    SCSkuActivity getScopedActivityMapping(@Param("goodsId") String goodsId,
                                          @Param("owner") ActivityOwnerVO owner);
}
