package groupbuy.ops.api.identity;

import groupbuy.ops.api.dto.OpsAuthDTO.LoginRequestDTO;
import groupbuy.ops.api.dto.PlatformAuthDTO.CodeResponseDTO;
import groupbuy.ops.api.dto.PlatformAuthDTO.EmailCodeRequestDTO;
import groupbuy.ops.api.dto.PlatformAuthDTO.EmailRequestDTO;
import groupbuy.ops.api.dto.PlatformAuthDTO.LoginResponseDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/** 开放平台统一身份认证协议。 */
@RequestMapping("/platform/api/v1/auth")
public interface PlatformAuthApi {

    /** 根据用户名和密码签发账号所属工作区的会话。 */
    @PostMapping("/login")
    ResponseEntity<Response<LoginResponseDTO>> login(@Valid @RequestBody LoginRequestDTO request);

    /** 向已验证邮箱申请一次性登录验证码。 */
    @PostMapping("/login-code")
    ResponseEntity<Response<CodeResponseDTO>> sendLoginCode(@Valid @RequestBody EmailRequestDTO request);

    /** 核验邮箱验证码后签发账号所属工作区的会话。 */
    @PostMapping("/login-by-email")
    ResponseEntity<Response<LoginResponseDTO>> loginByEmail(@Valid @RequestBody EmailCodeRequestDTO request);
}
