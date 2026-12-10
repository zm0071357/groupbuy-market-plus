package groupbuy.market.plus.domain.mall.adapter.port;

import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingDetailsVO;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingRelayResultVO;

/** 将可信商城身份及商铺申请提交给开放平台。 */
public interface IShopOnboardingRelayPort {

    /** 首次提交指定商城的申请。 */
    ShopOnboardingRelayResultVO submit(String mallId, String key, ShopOnboardingDetailsVO details);

    /** 查询指定商城的一份申请。 */
    ShopOnboardingRelayResultVO detail(String mallId, long id);

    /** 代所属商铺补交原申请。 */
    ShopOnboardingRelayResultVO resubmit(String mallId, long id, ShopOnboardingDetailsVO details);
}
