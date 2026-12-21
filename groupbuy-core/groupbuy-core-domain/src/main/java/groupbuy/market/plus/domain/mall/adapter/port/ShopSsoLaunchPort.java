package groupbuy.market.plus.domain.mall.adapter.port;

import groupbuy.market.plus.domain.mall.model.valobj.ShopSsoLaunchVO;

/** 向工作区服务申请指定商城员工的一次性跳转凭证。 */
public interface ShopSsoLaunchPort {

    /** 传递已认证的商城归属及单店登录标识。 */
    ShopSsoLaunchVO.Result launch(String mallId, ShopSsoLaunchVO.Request request);
}
