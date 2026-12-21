package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.ShopSsoDTO.ExchangeRequestDTO;
import groupbuy.ops.api.dto.ShopSsoDTO.ExchangeResponseDTO;
import groupbuy.ops.api.dto.ShopSsoDTO.LaunchRequestDTO;
import groupbuy.ops.api.dto.ShopSsoDTO.LaunchResponseDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.shop.ShopSsoApi;
import groupbuy.ops.cases.shopsso.ShopSsoCaseService;
import groupbuy.ops.domain.shopsso.ShopSsoException;
import groupbuy.ops.domain.shopsso.ShopSsoTokenPort;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopIntakeServiceInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Set;

/** 单店工作区的一次性跳转签发和浏览器兑换入口。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class ShopSsoController implements ShopSsoApi {
    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    private final ShopSsoCaseService sso;
    private final URI workspaceUrl;

    public ShopSsoController(ShopSsoCaseService sso,
            @Value("${groupbuy.shop-sso.workspace-url:${GROUPBUY_SHOP_SSO_WORKSPACE_URL:}}") String workspaceUrl) {
        this.sso = sso;
        this.workspaceUrl = configuredWorkspace(workspaceUrl);
    }

    @Override
    public ResponseEntity<Response<LaunchResponseDTO>> launch(LaunchRequestDTO request) {
        if (workspaceUrl == null) {
            throw ShopSsoException.workspaceUnavailable();
        }
        String launchCode = sso.launch(ShopIntakeServiceInterceptor.requireMallId(),
                request.operatorId(), request.mallSessionId(), request.externalShopId());
        // 将凭证放在页面片段，避免进入普通 HTTP 请求路径和来源头。
        var data = new LaunchResponseDTO(workspaceUrl.toASCIIString() + "#launchCode=" + launchCode,
                ShopSsoTokenPort.LAUNCH_VALIDITY_SECONDS);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(Response.success(data));
    }

    @Override
    public ResponseEntity<Response<ExchangeResponseDTO>> exchange(ExchangeRequestDTO request) {
        var result = sso.exchange(request.launchCode());
        var session = result.session();
        var data = new ExchangeResponseDTO(result.workspaceToken(), session.mallId(), session.mallName(),
                session.merchantId(), session.shopName(), session.permission(), session.shopEligibility(),
                ShopSsoTokenPort.WORKSPACE_IDLE_TIMEOUT_SECONDS);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }

    private static URI configuredWorkspace(String value) {
        if (value.isBlank()) {
            return null;
        }
        URI uri = URI.create(value);
        boolean tls = "https".equalsIgnoreCase(uri.getScheme());
        boolean local = "http".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                && LOOPBACK_HOSTS.contains(uri.getHost());
        if ((!tls && !local) || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getQuery() != null || uri.getFragment() != null || !"/workspace/shop".equals(uri.getPath())) {
            throw new IllegalStateException("商铺工作区地址须为受信任的 /workspace/shop 页面");
        }
        return uri;
    }
}
