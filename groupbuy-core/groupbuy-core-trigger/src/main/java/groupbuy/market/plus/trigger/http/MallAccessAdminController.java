package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.MallAccessDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.mall.model.valobj.IssuedMallCredentialVO;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

/** 运营后台登记商城、调整配置与轮换凭证。 */
@RestController
@RequestMapping("/admin/group-buy/malls")
public class MallAccessAdminController {

    @Resource
    private MallAccessService service;

    /** 按商城 ID 分页查询登记信息。 */
    @GetMapping
    public Response<List<MallAccessDTO.Mall>> list(@RequestParam(defaultValue = "") String afterMallId,
                                                   @RequestParam(defaultValue = "20") int limit) {
        return success(service.list(afterMallId, limit).stream().map(mall ->
                new MallAccessDTO.Mall(mall.mallId(), mall.name(), mall.enabled(), mall.callbackUrl())).toList());
    }

    /** 查询指定商城的当前配置，供开放平台审核和通知任务使用。 */
    @GetMapping("/{mallId}")
    public ResponseEntity<Response<MallAccessDTO.Mall>> detail(@PathVariable("mallId") String mallId) {
        var mall = service.find(mallId);
        if (mall == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(success(new MallAccessDTO.Mall(mall.mallId(), mall.name(), mall.enabled(), mall.callbackUrl())));
    }

    /** 登记商城并返回其首次凭证明文。 */
    @PostMapping
    public ResponseEntity<Response<MallAccessDTO.Credential>> register(@RequestBody MallAccessDTO.Register request) {
        return credential(service.register(request.mallId(), request.name(), request.callbackUrl()));
    }

    /** 正式开通指定入驻申请，重复请求只返回商城标识。 */
    @PutMapping("/onboarding/{onboardingId}")
    public ResponseEntity<Response<MallAccessDTO.Credential>> registerOnboarding(
            @PathVariable String onboardingId, @RequestBody MallAccessDTO.Register request) {
        return credential(service.registerOnboarding(onboardingId, request.mallId(), request.name(), request.callbackUrl()));
    }

    /** 修改商城名称、启用状态与回调地址。 */
    @PutMapping("/{mallId}")
    public Response<Void> update(@PathVariable String mallId, @RequestBody MallAccessDTO.Update request) {
        service.update(mallId, request.name(), request.enabled(), request.callbackUrl());
        return success(null);
    }

    /** 修改商城名称及回调地址。 */
    @PutMapping("/{mallId}/profile")
    public Response<Void> updateProfile(@PathVariable String mallId, @RequestBody MallAccessDTO.UpdateProfileRequestDTO request) {
        service.updateProfile(mallId, request.name(), request.callbackUrl());
        return success(null);
    }

    /** 启用或停用商城接入。 */
    @PutMapping("/{mallId}/enabled")
    public Response<Void> updateEnabled(@PathVariable String mallId, @RequestBody MallAccessDTO.UpdateEnabledRequestDTO request) {
        service.updateEnabled(mallId, request.enabled());
        return success(null);
    }

    /** 轮换指定商城的接入凭证。 */
    @PostMapping("/{mallId}/rotate-credential")
    public ResponseEntity<Response<MallAccessDTO.Credential>> rotateCredential(@PathVariable String mallId) {
        return credential(service.rotateCredential(mallId));
    }

    /** 返回统一结构的业务错误。 */
    @ExceptionHandler(AppException.class)
    public Response<Void> businessError(AppException exception) {
        return Response.<Void>builder().code(exception.getCode()).info(exception.getInfo()).build();
    }

    private ResponseEntity<Response<MallAccessDTO.Credential>> credential(IssuedMallCredentialVO credential) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(success(new MallAccessDTO.Credential(credential.mallId(), credential.token())));
    }

    private <T> Response<T> success(T data) {
        ResponseCodeEnum code = ResponseCodeEnum.SUCCESS;
        return Response.<T>builder().code(code.getCode()).info(code.getInfo()).data(data).build();
    }
}
