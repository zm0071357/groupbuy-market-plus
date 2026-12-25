package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.*;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.developer.IDeveloperMallCollaborationCaseService;
import groupbuy.ops.cases.mall.developer.DeveloperInvitationCaseService;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import static groupbuy.ops.trigger.http.DeveloperMallDtoAssembler.page;
import static groupbuy.ops.trigger.http.DeveloperMallDtoAssembler.response;

/** 使用当前开发者会话访问指定商城，账号标识不从前端请求接收。 */
@MerchantFeatureComponent
@MerchantApiEndpoint
@RestController
public class DeveloperMallController implements DeveloperMallApi {
    @Resource
    private DeveloperMallService malls;
    @Resource
    private DeveloperInvitationCaseService invitations;
    @Resource
    private IDeveloperMallCollaborationCaseService collaboration;

    @Override
    public ResponseEntity<Response<PageResponseDTO<AccessResponseDTO>>> listAccess(long after, int limit) {
        return response(page(malls.listAccess(actor(), after, limit), DeveloperMallDtoAssembler::access));
    }

    @Override
    public ResponseEntity<Response<AccessResponseDTO>> detail(String mallId) {
        return response(DeveloperMallDtoAssembler.access(malls.detail(actor(), mallId)));
    }

    @Override
    public ResponseEntity<Response<PageResponseDTO<MemberResponseDTO>>> members(String mallId, long after, int limit) {
        return response(page(malls.members(actor(), mallId, after, limit), DeveloperMallDtoAssembler::member));
    }

    @Override
    public ResponseEntity<Response<Void>> updateMember(String mallId, long accountId, PermissionsRequestDTO request) {
        malls.updateMember(actor(), mallId, accountId, request.permissions());
        return response(null);
    }

    @Override
    public ResponseEntity<Response<Void>> removeMember(String mallId, long accountId) {
        malls.removeMember(actor(), mallId, accountId);
        return response(null);
    }

    @Override
    public ResponseEntity<Response<InvitationResponseDTO>> invite(String mallId, InvitationRequestDTO request) {
        return response(DeveloperMallDtoAssembler.invitation(
                invitations.send(actor(), mallId, request.email(), request.permissions())));
    }

    @Override
    public ResponseEntity<Response<PageResponseDTO<InvitationResponseDTO>>> issuedInvitations(String mallId, long after,
                                                                                                int limit) {
        return response(page(malls.issuedInvitations(actor(), mallId, after, limit), DeveloperMallDtoAssembler::invitation));
    }

    @Override
    public ResponseEntity<Response<Void>> revokeInvitation(String mallId, long id) {
        malls.revokeInvitation(actor(), mallId, id);
        return response(null);
    }

    @Override
    public ResponseEntity<Response<PageResponseDTO<InvitationResponseDTO>>> receivedInvitations(long after, int limit) {
        return response(page(malls.receivedInvitations(actor(), after, limit), DeveloperMallDtoAssembler::invitation));
    }

    @Override
    public ResponseEntity<Response<Void>> acceptInvitation(long id) {
        collaboration.acceptInvitation(actor(), id);
        return response(null);
    }

    @Override
    public ResponseEntity<Response<TransferResponseDTO>> startTransfer(String mallId, TransferRequestDTO request) {
        long targetAccount;
        try {
            targetAccount = Long.parseLong(request.accountId());
        } catch (NumberFormatException invalid) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
        }
        if (targetAccount < 1) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
        }
        return response(DeveloperMallDtoAssembler.transfer(malls.startTransfer(actor(), mallId, targetAccount)));
    }

    @Override
    public ResponseEntity<Response<PageResponseDTO<TransferResponseDTO>>> issuedTransfers(String mallId, long after,
                                                                                              int limit) {
        return response(page(malls.issuedTransfers(actor(), mallId, after, limit), DeveloperMallDtoAssembler::transfer));
    }

    @Override
    public ResponseEntity<Response<Void>> cancelTransfer(String mallId, long id) {
        malls.cancelTransfer(actor(), mallId, id);
        return response(null);
    }

    @Override
    public ResponseEntity<Response<PageResponseDTO<TransferResponseDTO>>> receivedTransfers(long after, int limit) {
        return response(page(malls.receivedTransfers(actor(), after, limit), DeveloperMallDtoAssembler::transfer));
    }

    @Override
    public ResponseEntity<Response<Void>> acceptTransfer(long id) {
        collaboration.acceptTransfer(actor(), id);
        return response(null);
    }

    @Override
    public ResponseEntity<Response<TransferResponseDTO>> applyForRecovery(RecoveryRequestDTO request) {
        return response(DeveloperMallDtoAssembler.transfer(malls.applyForRecovery(actor(), request.mallId(), request.evidence())));
    }

    @Override
    public ResponseEntity<Response<PageResponseDTO<TransferResponseDTO>>> ownRecoveryRequests(long after, int limit) {
        return response(page(malls.ownRecoveryRequests(actor(), after, limit), DeveloperMallDtoAssembler::transfer));
    }

    private static long actor() {
        return MerchantSessionInterceptor.requireIdentity().requireMallApplicantId();
    }
}
