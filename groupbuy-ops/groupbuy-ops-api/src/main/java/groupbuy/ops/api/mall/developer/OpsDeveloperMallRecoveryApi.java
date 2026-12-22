package groupbuy.ops.api.mall.developer;

import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.PageResponseDTO;
import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.RecoveryReviewRequestDTO;
import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.TransferResponseDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 平台运营查看和核验商城归属申诉。 */
@RequestMapping(OpsDeveloperMallRecoveryApi.BASE)
public interface OpsDeveloperMallRecoveryApi {
    String BASE = "/ops/api/v1/developer-mall-recovery";

    @GetMapping
    ResponseEntity<Response<PageResponseDTO<TransferResponseDTO>>> list(
            @RequestParam(value = "status", defaultValue = "PENDING_REVIEW") String status,
            @RequestParam(value = "after", defaultValue = "0") long after, @RequestParam(value = "limit", defaultValue = "30") int limit);

    @PostMapping("/{id}/review")
    ResponseEntity<Response<Void>> review(@PathVariable("id") long id, @RequestBody @Valid RecoveryReviewRequestDTO request);
}
