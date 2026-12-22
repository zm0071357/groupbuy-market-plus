package groupbuy.ops.api.mall.developer;

import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.*;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 获取本人商城及邀请，按商城权限管理成员与接任。 */
@RequestMapping(DeveloperMallApi.BASE)
public interface DeveloperMallApi {
    String BASE = "/merchant/api/v1/developer-malls";

    @GetMapping
    ResponseEntity<Response<PageResponseDTO<AccessResponseDTO>>> listAccess(@RequestParam(value = "after", defaultValue = "0") long after,
                                                                           @RequestParam(value = "limit", defaultValue = "30") int limit);

    @GetMapping("/{mallId}")
    ResponseEntity<Response<AccessResponseDTO>> detail(@PathVariable("mallId") String mallId);

    @GetMapping("/{mallId}/members")
    ResponseEntity<Response<PageResponseDTO<MemberResponseDTO>>> members(@PathVariable("mallId") String mallId,
                                                                          @RequestParam(value = "after", defaultValue = "0") long after,
                                                                          @RequestParam(value = "limit", defaultValue = "30") int limit);

    @PutMapping("/{mallId}/members/{accountId}")
    ResponseEntity<Response<Void>> updateMember(@PathVariable("mallId") String mallId, @PathVariable("accountId") long accountId,
                                                 @RequestBody @Valid PermissionsRequestDTO request);

    @DeleteMapping("/{mallId}/members/{accountId}")
    ResponseEntity<Response<Void>> removeMember(@PathVariable("mallId") String mallId, @PathVariable("accountId") long accountId);

    @PostMapping("/{mallId}/invitations")
    ResponseEntity<Response<InvitationResponseDTO>> invite(@PathVariable("mallId") String mallId,
                                                           @RequestBody @Valid InvitationRequestDTO request);

    @GetMapping("/{mallId}/invitations")
    ResponseEntity<Response<PageResponseDTO<InvitationResponseDTO>>> issuedInvitations(
            @PathVariable("mallId") String mallId, @RequestParam(value = "after", defaultValue = "0") long after,
            @RequestParam(value = "limit", defaultValue = "30") int limit);

    @DeleteMapping("/{mallId}/invitations/{id}")
    ResponseEntity<Response<Void>> revokeInvitation(@PathVariable("mallId") String mallId, @PathVariable("id") long id);

    @GetMapping("/invitations")
    ResponseEntity<Response<PageResponseDTO<InvitationResponseDTO>>> receivedInvitations(
            @RequestParam(value = "after", defaultValue = "0") long after, @RequestParam(value = "limit", defaultValue = "30") int limit);

    @PostMapping("/invitations/{id}/accept")
    ResponseEntity<Response<Void>> acceptInvitation(@PathVariable("id") long id);

    @PostMapping("/{mallId}/transfers")
    ResponseEntity<Response<TransferResponseDTO>> startTransfer(@PathVariable("mallId") String mallId,
                                                                @RequestBody @Valid TransferRequestDTO request);

    @GetMapping("/{mallId}/transfers")
    ResponseEntity<Response<PageResponseDTO<TransferResponseDTO>>> issuedTransfers(
            @PathVariable("mallId") String mallId, @RequestParam(value = "after", defaultValue = "0") long after,
            @RequestParam(value = "limit", defaultValue = "30") int limit);

    @PostMapping("/{mallId}/transfers/{id}/cancel")
    ResponseEntity<Response<Void>> cancelTransfer(@PathVariable("mallId") String mallId, @PathVariable("id") long id);

    @GetMapping("/transfers")
    ResponseEntity<Response<PageResponseDTO<TransferResponseDTO>>> receivedTransfers(
            @RequestParam(value = "after", defaultValue = "0") long after, @RequestParam(value = "limit", defaultValue = "30") int limit);

    @PostMapping("/transfers/{id}/accept")
    ResponseEntity<Response<Void>> acceptTransfer(@PathVariable("id") long id);

    @PostMapping("/recovery-requests")
    ResponseEntity<Response<TransferResponseDTO>> applyForRecovery(@RequestBody @Valid RecoveryRequestDTO request);

    @GetMapping("/recovery-requests")
    ResponseEntity<Response<PageResponseDTO<TransferResponseDTO>>> ownRecoveryRequests(
            @RequestParam(value = "after", defaultValue = "0") long after, @RequestParam(value = "limit", defaultValue = "30") int limit);
}
