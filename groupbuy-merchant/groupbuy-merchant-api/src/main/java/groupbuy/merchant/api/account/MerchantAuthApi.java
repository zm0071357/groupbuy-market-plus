package groupbuy.merchant.api.account;

import groupbuy.merchant.api.dto.MerchantAuthDTO.CurrentUserResponse;
import groupbuy.merchant.api.dto.MerchantAuthDTO.LoginRequest;
import groupbuy.merchant.api.dto.MerchantAuthDTO.LoginResponse;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegisterRequest;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegistrationCodeRequest;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegistrationCodeResponse;
import groupbuy.merchant.api.response.Response;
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
    ResponseEntity<Response<RegistrationCodeResponse>> sendRegistrationCode(@Valid @RequestBody RegistrationCodeRequest request);

    @PostMapping("/register")
    ResponseEntity<Response<LoginResponse>> register(@Valid @RequestBody RegisterRequest request);

    @PostMapping("/login")
    ResponseEntity<Response<LoginResponse>> login(@Valid @RequestBody LoginRequest request);

    @GetMapping("/me")
    ResponseEntity<Response<CurrentUserResponse>> me();

    @PostMapping("/logout")
    ResponseEntity<Response<Void>> logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization);
}
