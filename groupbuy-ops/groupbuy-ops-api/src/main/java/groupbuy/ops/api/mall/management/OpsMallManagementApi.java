package groupbuy.ops.api.mall.management;

import groupbuy.ops.api.mall.management.dto.MallManagementDTO.CredentialResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.GameplayDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.MallResponseDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.RegisterRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.SetGameplayRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateEnabledRequestDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.UpdateNameRequestDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.account.ops.OpsAuthApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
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

    /** 登记商城并一次性返回首份凭证。 */
    @PostMapping
    ResponseEntity<Response<CredentialResponseDTO>> register(@Valid @RequestBody RegisterRequestDTO request);

    /** 修改商城名称。 */
    @PutMapping("/{mallId}/profile")
    Response<Void> rename(@Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId,
                          @Valid @RequestBody UpdateNameRequestDTO request);

    /** 启用或停用商城的新业务。 */
    @PutMapping("/{mallId}/enabled")
    Response<Void> setEnabled(@Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId,
                              @Valid @RequestBody UpdateEnabledRequestDTO request);

    /** 查询商城当前允许的玩法。 */
    @GetMapping("/{mallId}/gameplay")
    Response<GameplayDTO> gameplay(@Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId);

    /** 保存商城当前允许的玩法。 */
    @PutMapping("/{mallId}/gameplay")
    Response<GameplayDTO> setGameplay(@Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId,
                                      @Valid @RequestBody SetGameplayRequestDTO request);

    /** 签发新凭证，旧凭证立即失效。 */
    @PostMapping("/{mallId}/rotate-credential")
    ResponseEntity<Response<CredentialResponseDTO>> rotateCredential(
            @Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId);
}
