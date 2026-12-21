package groupbuy.market.plus.domain.mall.service;

import groupbuy.market.plus.domain.mall.adapter.port.ShopSsoLaunchPort;
import groupbuy.market.plus.domain.mall.model.valobj.ShopSsoLaunchVO;
import org.springframework.stereotype.Service;

/** 由正式接入的商城发起单店登录。 */
@Service
public class ShopSsoLaunchService {
    private final ShopSsoLaunchPort port;

    public ShopSsoLaunchService(ShopSsoLaunchPort port) {
        this.port = port;
    }

    /** 交由工作区核验商城授权后签发跳转凭证。 */
    public ShopSsoLaunchVO.Result launch(String mallId, ShopSsoLaunchVO.Request request) {
        return port.launch(mallId, request);
    }
}
