package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopMallStatusPort;
import groupbuy.ops.infrastructure.gateway.CoreMallRegistrationGatewayService;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallProfileResponseDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 通过核心权威配置判断商城当前是否可用。 */
@Component
public class ShopMallStatusPort implements IShopMallStatusPort {

    @Resource
    private CoreMallRegistrationGatewayService core;

    @Override
    public boolean isEnabled(String mallId) {
        return core.findProfile(mallId).map(CoreMallProfileResponseDTO::enabled).orElse(false);
    }
}
