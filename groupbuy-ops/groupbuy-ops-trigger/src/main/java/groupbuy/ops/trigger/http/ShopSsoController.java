package groupbuy.ops.trigger.http;

import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.ExchangeRequestDTO;
import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.ExchangeResponseDTO;
import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.LaunchRequestDTO;
import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.LaunchResponseDTO;
import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.OperationsExchangeResponseDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.shop.access.ShopSsoApi;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsAuthorizationPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.adapter.port.ShopSsoTokenPort;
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

/** 单店和商城运营工作区的短时跳转签发与会话兑换。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class ShopSsoController implements ShopSsoApi {
    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    private static final String SHOP_WORKSPACE = "/workspace/shop";
    private static final String OPERATIONS_WORKSPACE = "/workspace/mall";

    private final ShopSsoCaseService sso;
    private final MallOperationsSsoCaseService operations;
    private final URI workspaceUrl;
    private final URI operationsUrl;

    public ShopSsoController(ShopSsoCaseService sso, MallOperationsSsoCaseService operations,
            @Value("${groupbuy.shop-sso.workspace-url:${GROUPBUY_SHOP_SSO_WORKSPACE_URL:}}") String workspaceUrl,
            @Value("${groupbuy.mall.operations.workspace-url:${GROUPBUY_MALL_OPERATIONS_WORKSPACE_URL:}}") String operationsUrl) {
        this.sso = sso;
        this.operations = operations;
        this.workspaceUrl = configuredWorkspace(workspaceUrl, SHOP_WORKSPACE);
        URI registeredOperationsUrl = configuredWorkspace(operationsUrl, OPERATIONS_WORKSPACE);
        this.operationsUrl = registeredOperationsUrl == null && this.workspaceUrl != null
                ? this.workspaceUrl.resolve(OPERATIONS_WORKSPACE) : registeredOperationsUrl;
    }

    @Override
    public ResponseEntity<Response<LaunchResponseDTO>> launch(LaunchRequestDTO request) {
        String scope = request.scope();
        String mallId = ShopIntakeServiceInterceptor.requireMallId();
        if (scope == null || "SHOP".equals(scope)) {
            requireUrl(workspaceUrl);
            return launchResponse(workspaceUrl, sso.launch(mallId, request.operatorId(),
                    request.mallSessionId(), request.externalShopId()));
        }
        if (!MallOperationsAuthorizationPort.SCOPE.equals(scope) || request.externalShopId() != null) {
            throw ShopSsoException.invalidRequest();
        }
        requireUrl(operationsUrl);
        return launchResponse(operationsUrl, operations.launch(mallId, request.operatorId(), request.mallSessionId()));
    }

    @Override
    public ResponseEntity<Response<OperationsExchangeResponseDTO>> operationsExchange(ExchangeRequestDTO request) {
        var result = operations.exchange(request.launchCode());
        var session = result.session();
        var data = new OperationsExchangeResponseDTO(result.workspaceToken(), session.mallId(), session.mallName(),
                ShopSsoTokenPort.WORKSPACE_IDLE_TIMEOUT_SECONDS);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }

    private static ResponseEntity<Response<LaunchResponseDTO>> launchResponse(URI uri, String launchCode) {
        // 将凭证放在页面片段，避免进入普通 HTTP 请求路径和来源头。
        var data = new LaunchResponseDTO(uri.toASCIIString() + "#launchCode=" + launchCode,
                ShopSsoTokenPort.LAUNCH_VALIDITY_SECONDS);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(Response.success(data));
    }

    private static void requireUrl(URI url) {
        if (url == null) {
            throw ShopSsoException.workspaceUnavailable();
        }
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

    private static URI configuredWorkspace(String value, String path) {
        if (value.isBlank()) {
            return null;
        }
        URI uri = URI.create(value);
        boolean tls = "https".equalsIgnoreCase(uri.getScheme());
        boolean local = "http".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                && LOOPBACK_HOSTS.contains(uri.getHost());
        if ((!tls && !local) || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getQuery() != null || uri.getFragment() != null || !path.equals(uri.getPath())) {
            throw new IllegalStateException("工作区地址须为受信任的 " + path + " 页面");
        }
        return uri;
    }
}
