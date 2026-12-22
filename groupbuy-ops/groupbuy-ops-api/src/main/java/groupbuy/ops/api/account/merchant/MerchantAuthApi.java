package groupbuy.ops.api.account.merchant;

import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.CurrentUserResponseDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.LoginRequestDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.LoginResponseDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.RegisterRequestDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.RegistrationCodeRequestDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.RegistrationCodeResponseDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

/** 商家平台注册、登录及会话查询协议。 */
@RequestMapping("/merchant/api/v1/auth")
public interface MerchantAuthApi {

    @PostMapping("/registration-code")
    ResponseEntity<Response<RegistrationCodeResponseDTO>> sendRegistrationCode(@Valid @RequestBody RegistrationCodeRequestDTO request);

    @PostMapping("/register")
    ResponseEntity<Response<LoginResponseDTO>> register(@Valid @RequestBody RegisterRequestDTO request);

    @PostMapping("/login")
    ResponseEntity<Response<LoginResponseDTO>> login(@Valid @RequestBody LoginRequestDTO request);

    @PostMapping("/registration-notice")
    ResponseEntity<Response<Void>> resendRegistrationNotice(@Valid @RequestBody LoginRequestDTO request);

    @GetMapping("/me")
    ResponseEntity<Response<CurrentUserResponseDTO>> me();

    @PostMapping("/logout")
    ResponseEntity<Response<Void>> logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization);
}
