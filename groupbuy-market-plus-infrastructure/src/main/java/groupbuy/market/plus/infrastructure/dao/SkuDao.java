package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.po.Sku;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SkuDao {

    Sku getSkuByGoodsId(String goodsId);

    /** 按商城和商家的外部商品号定位中台商品。 */
    Sku getScopedSkuByGoodsId(@Param("goodsId") String goodsId, @Param("owner") ActivityOwnerVO owner);
}
