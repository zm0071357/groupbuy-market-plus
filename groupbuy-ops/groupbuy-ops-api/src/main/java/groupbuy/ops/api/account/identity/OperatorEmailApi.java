package groupbuy.ops.api.account.identity;

import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.CodeResponseDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.EmailCodeRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.EmailRequestDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.account.ops.OpsAuthApi;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/** 已登录操作员验证并绑定本人邮箱的 HTTP 契约。 */
@RequestMapping(OperatorEmailApi.BASE)
public interface OperatorEmailApi {

    String BASE = OpsAuthApi.API_BASE + "/auth/email";

    /** 向待绑定邮箱申请一次性验证码。 */
    @PostMapping("/code")
    ResponseEntity<Response<CodeResponseDTO>> send(@Valid @RequestBody EmailRequestDTO request);

    /** 校验验证码并将邮箱绑定至当前账号。 */
    @PostMapping("/bind")
    ResponseEntity<Response<Void>> bind(@Valid @RequestBody EmailCodeRequestDTO request);
}
