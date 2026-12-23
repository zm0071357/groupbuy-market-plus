package groupbuy.ops.api.mall.management;

import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

/** 商城运营工作台的玩法和优惠策略设置。 */
@RequestMapping("/workspace/api/v1/mall/activity-policy")
public interface MallActivityPolicyApi {

    /** 查询商城保存的设置。 */
    @GetMapping
    ResponseEntity<Response<PolicyResponseDTO>> get();

    /** 保存本商城的设置。 */
    @PutMapping
    ResponseEntity<Response<PolicyResponseDTO>> save(@Valid @RequestBody PolicyRequestDTO request);

    /** 可用玩法和优惠策略列表，空列表表示全部关闭。 */
    record PolicyRequestDTO(
            @NotNull @Size(max = 3) List<@NotBlank String> enabledPlayTypes,
            @NotNull @Size(max = 5) List<@NotBlank String> enabledDiscountStrategies) {}

    /** 商城保存的玩法和优惠策略。 */
    record PolicyResponseDTO(List<String> enabledPlayTypes, List<String> enabledDiscountStrategies) {}
}
