package groupbuy.ops.trigger.http;

import groupbuy.ops.domain.mall.management.model.valobj.MallNotificationConfigVO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.CredentialResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.InternalDeveloperResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.MallResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.RegisterRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateEnabledRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateNameRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateNotificationRequestDTO;
import groupbuy.ops.api.mall.management.OpsMallManagementApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.management.IMallManagementCaseService;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.MallVO;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 受理已接入商城列表和管理请求。 */
@RestController
public class OpsMallManagementController implements OpsMallManagementApi {
    @Resource
    private IMallManagementCaseService malls;

    @Override
    public Response<List<MallResponseDTO>> list(String afterMallId, int limit) {
        return Response.success(malls.list(OpsSessionInterceptor.requireIdentity(), afterMallId, limit).stream()
                .map(this::mallResponse).toList());
    }

    @Override
    public Response<MallResponseDTO> detail(String mallId) {
        return Response.success(mallResponse(malls.detail(OpsSessionInterceptor.requireIdentity(), mallId)));
    }

    @Override
    public Response<List<InternalDeveloperResponseDTO>> internalDevelopers(String query, int limit) {
        return Response.success(malls.internalDevelopers(OpsSessionInterceptor.requireIdentity(), query, limit).stream()
                .map(developer -> new InternalDeveloperResponseDTO(developer.id(), developer.username(), developer.displayName()))
                .toList());
    }

    @Override
    public ResponseEntity<Response<CredentialResponseDTO>> register(RegisterRequestDTO request) {
        return credential(malls.register(OpsSessionInterceptor.requireIdentity(), request.mallId(), request.name(), request.ownerAccountId(),
                new MallNotificationConfigVO(request.notifyType(), request.callbackUrl(), request.mqExchange(), request.mqRoutingKey())));
    }

    @Override
    public Response<Void> rename(String mallId, UpdateNameRequestDTO request) {
        malls.update(OpsSessionInterceptor.requireIdentity(), mallId, request.name(),
                new MallNotificationConfigVO(request.notifyType(), request.callbackUrl(), request.mqExchange(), request.mqRoutingKey()));
        return Response.success(null);
    }

    @Override
    public Response<Void> updateNotification(String mallId, UpdateNotificationRequestDTO request) {
        malls.updateNotification(OpsSessionInterceptor.requireIdentity(), mallId,
                new MallNotificationConfigVO(request.notifyType(), request.callbackUrl(), request.mqExchange(), request.mqRoutingKey()));
        return Response.success(null);
    }

    @Override
    public Response<Void> setEnabled(String mallId, UpdateEnabledRequestDTO request) {
        malls.setEnabled(OpsSessionInterceptor.requireIdentity(), mallId, request.enabled());
        return Response.success(null);
    }

    @Override
    public ResponseEntity<Response<CredentialResponseDTO>> rotateCredential(String mallId) {
        return credential(malls.rotateCredential(OpsSessionInterceptor.requireIdentity(), mallId));
    }

    private MallResponseDTO mallResponse(MallVO mall) {
        return new MallResponseDTO(mall.mallId(), mall.name(), mall.enabled(), mall.scope().name(),
                mall.notifyType(), mall.callbackUrl(), mall.mqExchange(), mall.mqRoutingKey(), mall.ownerAccountId());
    }

    private ResponseEntity<Response<CredentialResponseDTO>> credential(CredentialVO value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new CredentialResponseDTO(value.mallId(), value.token())));
    }
}
