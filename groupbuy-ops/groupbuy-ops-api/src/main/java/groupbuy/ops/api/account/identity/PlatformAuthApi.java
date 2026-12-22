package groupbuy.ops.api.account.identity;

import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.LoginRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.ActivateRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.CodeResponseDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.EmailCodeRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.EmailRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.LoginResponseDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

/** 开放平台统一身份认证协议。 */
@RequestMapping("/platform/api/v1/auth")
public interface PlatformAuthApi {

    /** 根据用户名和密码签发账号所属工作区的会话。 */
    @PostMapping("/login")
    ResponseEntity<Response<LoginResponseDTO>> login(@Valid @RequestBody LoginRequestDTO request);

    /** 向已验证或等待首次激活的邮箱受理一次性登录验证码。 */
    @PostMapping("/login-code")
    ResponseEntity<Response<CodeResponseDTO>> sendLoginCode(@Valid @RequestBody EmailRequestDTO request);

    /** 核验邮箱验证码后签发普通会话或单用途激活凭证。 */
    @PostMapping("/login-by-email")
    ResponseEntity<Response<LoginResponseDTO>> loginByEmail(@Valid @RequestBody EmailCodeRequestDTO request);

    /** 为通过邮箱验证的新联系人设置密码并签发普通会话。 */
    @PostMapping("/activate")
    ResponseEntity<Response<LoginResponseDTO>> activate(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody ActivateRequestDTO request);
}
