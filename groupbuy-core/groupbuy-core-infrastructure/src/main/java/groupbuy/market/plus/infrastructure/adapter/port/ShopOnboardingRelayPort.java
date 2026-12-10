package groupbuy.market.plus.infrastructure.adapter.port;

import groupbuy.market.plus.domain.mall.adapter.port.IShopOnboardingRelayPort;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingDetailsVO;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingRelayResultVO;
import groupbuy.market.plus.infrastructure.gateway.ShopOnboardingGateway;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Map;

/** 将服务端确认的商城与申请参数映射到内网接口。 */
@Component
public class ShopOnboardingRelayPort implements IShopOnboardingRelayPort {

    @Resource
    private ShopOnboardingGateway gateway;

    @Override
    public ShopOnboardingRelayResultVO submit(String mallId, String key, ShopOnboardingDetailsVO details) {
        return gateway.exchange(mallId, "", "POST", key, Map.of("externalShopId", details.externalShopId(),
                "shopName", details.shopName(), "phone", details.phone(), "email", details.email()));
    }

    @Override
    public ShopOnboardingRelayResultVO detail(String mallId, long id) {
        return gateway.exchange(mallId, "/" + id, "GET", null, null);
    }

    @Override
    public ShopOnboardingRelayResultVO resubmit(String mallId, long id, ShopOnboardingDetailsVO details) {
        return gateway.exchange(mallId, "/" + id + "/resubmit", "POST", null, Map.of("shopName", details.shopName(),
                "phone", details.phone(), "email", details.email(), "version", details.version()));
    }
}
