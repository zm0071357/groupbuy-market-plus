package groupbuy.ops.api.account.ops;

import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.CurrentUserResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.LoginRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.LoginResponseDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

/** 运营账号认证及当前会话的 HTTP 契约。 */
@RequestMapping(OpsAuthApi.API_BASE + "/auth")
public interface OpsAuthApi {

    String API_BASE = "/ops/api/v1";
    String PLATFORM_HEADER = "X-Ops-Platform";

    /** 使用账号和密码签发会话。 */
    @PostMapping("/login")
    ResponseEntity<Response<LoginResponseDTO>> login(@Valid @RequestBody LoginRequestDTO request,
            @RequestHeader(value = PLATFORM_HEADER, required = false) String platform);

    /** 查询当前会话的身份及授权信息。 */
    @GetMapping("/me")
    ResponseEntity<Response<CurrentUserResponseDTO>> me();

    /** 退出当前会话。 */
    @PostMapping("/logout")
    Response<Void> logout(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization);
}
