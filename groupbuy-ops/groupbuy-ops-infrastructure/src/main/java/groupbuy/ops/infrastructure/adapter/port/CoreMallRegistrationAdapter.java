package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.mall.adapter.port.CoreMallRegistrationPort;
import groupbuy.ops.infrastructure.gateway.CoreMallRegistrationGateway;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallRegistrationRequest;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 将核心商城登记 HTTP 响应转换为领域凭证。 */
@Component
public class CoreMallRegistrationAdapter implements CoreMallRegistrationPort {
    @Resource private CoreMallRegistrationGateway gateway;

    @Override
    public Credential register(String registrationId, String mallId, String name, String callbackUrl) {
        String token = gateway.register(registrationId, new CoreMallRegistrationRequest(mallId, name, callbackUrl));
        return new Credential(mallId, token);
    }
}
