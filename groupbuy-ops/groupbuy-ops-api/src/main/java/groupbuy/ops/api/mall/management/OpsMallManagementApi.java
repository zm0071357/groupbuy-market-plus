package groupbuy.ops.api.mall.management;

import groupbuy.ops.api.mall.management.dto.MallManagementDTO.CredentialResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.InternalDeveloperResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.MallResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.RegisterRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateEnabledRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateNameRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateNotificationRequestDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.account.ops.OpsAuthApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 运营人员管理已接入商城的 HTTP 接口。 */
@RequestMapping(OpsMallManagementApi.BASE)
public interface OpsMallManagementApi {
    String BASE = OpsAuthApi.API_BASE + "/config/malls";

    /** 按商城 ID 升序分页，空游标表示从头开始。 */
    @GetMapping
    Response<List<MallResponseDTO>> list(
            @Pattern(regexp = "(?:" + MALL_ID_PATTERN + ")?") @RequestParam(value = "afterMallId", defaultValue = "") String afterMallId,
            @Min(1) @Max(100) @RequestParam(value = "limit", defaultValue = "20") int limit);

    /** 读取当前平台允许访问的商城。 */
    @GetMapping("/{mallId}")
    Response<MallResponseDTO> detail(@Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId);

    /** 查询可登记为内部商城首任负责人的开发者账号。 */
    @GetMapping("/internal-developers")
    Response<List<InternalDeveloperResponseDTO>> internalDevelopers(
            @Size(max = 64) @RequestParam(value = "query", defaultValue = "") String query,
            @Min(1) @Max(50) @RequestParam(value = "limit", defaultValue = "20") int limit);

    /** 登记商城并一次性返回首份凭证。 */
    @PostMapping
    ResponseEntity<Response<CredentialResponseDTO>> register(@Valid @RequestBody RegisterRequestDTO request);

    /** 修改商城名称。 */
    @PutMapping("/{mallId}/profile")
    Response<Void> rename(@Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId,
                          @Valid @RequestBody UpdateNameRequestDTO request);

    /** 保存内部商城的交易通知方式。 */
    @PutMapping("/{mallId}/notification")
    Response<Void> updateNotification(@Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId,
                                      @Valid @RequestBody UpdateNotificationRequestDTO request);

    /** 启用或停用商城的新业务。 */
    @PutMapping("/{mallId}/enabled")
    Response<Void> setEnabled(@Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId,
                              @Valid @RequestBody UpdateEnabledRequestDTO request);

    /** 签发新凭证，旧凭证立即失效。 */
    @PostMapping("/{mallId}/rotate-credential")
    ResponseEntity<Response<CredentialResponseDTO>> rotateCredential(
            @Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId);
}
