package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.mall.onboarding.adapter.port.ICoreMallRegistrationPort;
import groupbuy.ops.infrastructure.gateway.CoreMallRegistrationGatewayService;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallRegistrationRequestDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 将核心商城登记 HTTP 响应转换为领域凭证。 */
@Component("coreMallRegistrationAdapter")
public class CoreMallRegistrationPort implements ICoreMallRegistrationPort {
    @Resource private CoreMallRegistrationGatewayService gateway;

    @Override
    public MallRegistrationCredentialVO register(String registrationId, String mallId, String name, String callbackUrl) {
        String token = gateway.register(registrationId, new CoreMallRegistrationRequestDTO(mallId, name, callbackUrl));
        return new MallRegistrationCredentialVO(mallId, token);
    }
}
