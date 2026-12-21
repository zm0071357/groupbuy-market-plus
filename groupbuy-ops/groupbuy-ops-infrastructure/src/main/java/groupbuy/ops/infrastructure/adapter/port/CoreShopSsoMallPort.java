package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.shop.access.adapter.port.ShopSsoMallPort;
import groupbuy.ops.infrastructure.gateway.CoreMallRegistrationGatewayService;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallProfileResponseDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** 以拼团核心配置作为商城当前状态和名称的权威来源。 */
@Component
public class CoreShopSsoMallPort implements ShopSsoMallPort {
    @Resource
    private CoreMallRegistrationGatewayService core;

    @Override
    public Optional<String> findEnabledName(String mallId) {
        return core.findProfile(mallId).filter(CoreMallProfileResponseDTO::enabled)
                .map(profile -> profile.name() == null || profile.name().isBlank() ? mallId : profile.name());
    }
}
