package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.management.dto.MallManagementDTO.CredentialResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.GameplayChangeDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.GameplayDTO;
import groupbuy.ops.cases.mall.management.MallGameplayCaseService;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.MallResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.RegisterRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.SetGameplayRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateEnabledRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateNameRequestDTO;
import groupbuy.ops.api.mall.management.OpsMallManagementApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.IMallManagementCaseService;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository.View;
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
    @Resource
    private MallGameplayCaseService gameplay;

    @Override
    public Response<List<MallResponseDTO>> list(String afterMallId, int limit) {
        return Response.success(malls.list(OpsSessionInterceptor.requireIdentity(), afterMallId, limit).stream()
                .map(mall -> new MallResponseDTO(mall.mallId(), mall.name(), mall.enabled())).toList());
    }

    @Override
    public ResponseEntity<Response<CredentialResponseDTO>> register(RegisterRequestDTO request) {
        return credential(malls.register(OpsSessionInterceptor.requireIdentity(), request.mallId(), request.name()));
    }

    @Override
    public Response<Void> rename(String mallId, UpdateNameRequestDTO request) {
        malls.rename(OpsSessionInterceptor.requireIdentity(), mallId, request.name());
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

    @Override
    public Response<GameplayDTO> gameplay(String mallId) {
        return Response.success(gameplayResponse(gameplay.read(OpsSessionInterceptor.requireIdentity(), mallId)));
    }

    @Override
    public Response<GameplayDTO> setGameplay(String mallId, SetGameplayRequestDTO request) {
        return Response.success(gameplayResponse(gameplay.update(OpsSessionInterceptor.requireIdentity(), mallId,
                request.allowedPlayTypes())));
    }

    private static GameplayDTO gameplayResponse(View view) {
        var change = view.latestChange();
        return new GameplayDTO(view.gameplay().playTypes(), change == null ? null :
                new GameplayChangeDTO(Long.toString(change.actorId()), change.changedAt(), change.description()));
    }

    private ResponseEntity<Response<CredentialResponseDTO>> credential(CredentialVO value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new CredentialResponseDTO(value.mallId(), value.token())));
    }
}
