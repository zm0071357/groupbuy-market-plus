package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.MallAccessDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.mall.model.valobj.IssuedMallCredentialVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallScope;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.domain.mall.service.WebhookKeyService;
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
import org.springframework.web.bind.annotation.RequestHeader;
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
    @Resource
    private WebhookKeyService webhookKeys;

    /** 按商城 ID 分页查询登记信息。 */
    @GetMapping
    public Response<List<MallAccessDTO.MallSummary>> list(@RequestParam(defaultValue = "") String afterMallId,
                                                          @RequestParam(defaultValue = "20") int limit,
                                                          @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                                          @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        return success(service.list(OpsMallScope.parse(scope), ownerAccountId, afterMallId, limit).stream().map(mall -> {
            MallNotificationConfigVO config = mall.notificationConfig();
            return new MallAccessDTO.MallSummary(mall.mallId(), mall.name(), mall.enabled(), mall.scope().name(),
                    config.notifyType(), config.callbackUrl(), config.mqExchange(), config.mqRoutingKey(), mall.ownerAccountId());
        }).toList());
    }

    /** 查询指定商城的当前配置，供开放平台审核和通知任务使用。 */
    @GetMapping("/{mallId}")
    public ResponseEntity<Response<MallAccessDTO.Mall>> detail(@PathVariable("mallId") String mallId,
                                                              @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                                              @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        var mall = service.find(OpsMallScope.parse(scope), ownerAccountId, mallId);
        if (mall == null) {
            return ResponseEntity.notFound().build();
        }
        MallNotificationConfigVO config = mall.notificationConfig();
        return ResponseEntity.ok(success(new MallAccessDTO.Mall(mall.mallId(), mall.name(), mall.enabled(),
                mall.callbackUrl(), mall.scope().name(), config.notifyType(), config.callbackUrl(),
                config.mqExchange(), config.mqRoutingKey(), mall.ownerAccountId())));
    }

    /** 登记商城并返回其首次凭证明文。 */
    @PostMapping
    public ResponseEntity<Response<MallAccessDTO.Credential>> register(@RequestBody MallAccessDTO.Register request,
                                                                      @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope) {
        return credential(service.register(OpsMallScope.parse(scope), request.mallId(), request.name(),
                new MallNotificationConfigVO(request.notifyType(), request.callbackUrl(), request.mqExchange(), request.mqRoutingKey()),
                request.ownerAccountId()));
    }

    /** 正式开通指定入驻申请，重复请求只返回商城标识。 */
    @PutMapping("/onboarding/{onboardingId}")
    public ResponseEntity<Response<MallAccessDTO.Credential>> registerOnboarding(
            @PathVariable String onboardingId, @RequestBody MallAccessDTO.RegisterOnboarding request,
            @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope) {
        if (OpsMallScope.parse(scope) != MallScope.EXTERNAL) {
            throw new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo());
        }
        return credential(service.registerOnboarding(onboardingId, request.mallId(), request.name(), request.callbackUrl()));
    }

    /** 更新商城名称和启用状态。 */
    @PutMapping("/{mallId}")
    public Response<Void> update(@PathVariable String mallId, @RequestBody MallAccessDTO.Update request,
                                 @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                 @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        service.update(OpsMallScope.parse(scope), ownerAccountId, mallId, request.name(), request.enabled());
        return success(null);
    }

    /** 更新商城名称及请求中包含的通知配置。 */
    @PutMapping("/{mallId}/profile")
    public Response<Void> updateProfile(@PathVariable String mallId, @RequestBody MallAccessDTO.UpdateProfileRequestDTO request,
                                        @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                        @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        MallNotificationConfigVO config = request.notifyType() == null && request.callbackUrl() == null
                && request.mqExchange() == null && request.mqRoutingKey() == null ? null
                : new MallNotificationConfigVO(request.notifyType(), request.callbackUrl(), request.mqExchange(), request.mqRoutingKey());
        service.updateProfile(OpsMallScope.parse(scope), ownerAccountId, mallId, request.name(), config);
        return success(null);
    }

    /** 保存内部商城交易通知配置。 */
    @PutMapping("/{mallId}/notification")
    public Response<Void> updateNotification(@PathVariable String mallId,
                                             @RequestBody MallAccessDTO.UpdateNotificationRequestDTO request,
                                             @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                             @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        service.updateNotification(OpsMallScope.parse(scope), ownerAccountId, mallId,
                new MallNotificationConfigVO(request.notifyType(), request.callbackUrl(), request.mqExchange(), request.mqRoutingKey()));
        return success(null);
    }

    /** 启用或停用商城接入。 */
    @PutMapping("/{mallId}/enabled")
    public Response<Void> updateEnabled(@PathVariable String mallId, @RequestBody MallAccessDTO.UpdateEnabledRequestDTO request,
                                        @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                        @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        service.updateEnabled(OpsMallScope.parse(scope), ownerAccountId, mallId, request.enabled());
        return success(null);
    }

    /** 轮换指定商城的接入凭证。 */
    @PostMapping("/{mallId}/rotate-credential")
    public ResponseEntity<Response<MallAccessDTO.Credential>> rotateCredential(@PathVariable String mallId,
                                                                              @RequestHeader(value = OpsMallScope.HEADER, required = false) String scope,
                                                                              @RequestParam(value = "ownerAccountId", required = false) Long ownerAccountId) {
        return credential(service.rotateCredential(OpsMallScope.parse(scope), ownerAccountId, mallId));
    }

    /** 仅外部商城可自助管理签名，已有内部商城继续沿用部署侧配置。 */
    @GetMapping("/{mallId}/webhook-key")
    public ResponseEntity<Response<MallAccessDTO.WebhookStatus>> webhookStatus(
            @PathVariable("mallId") String mallId, @RequestHeader(OpsMallScope.HEADER) String scope) {
        requireExternal(scope);
        var status = webhookKeys.status(mallId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(new MallAccessDTO.WebhookStatus(
                mallId, status.revision(), status.activeVersion(), status.pending(), status.legacy(), status.ready(),
                status.changedAt() == null ? null : status.changedAt().toString())));
    }

    /** 生成待启用版本，禁止缓存本次响应。 */
    @PostMapping("/{mallId}/webhook-key/generate")
    public ResponseEntity<Response<MallAccessDTO.WebhookSecret>> generateWebhook(
            @PathVariable("mallId") String mallId, @RequestHeader(OpsMallScope.HEADER) String scope,
            @RequestBody MallAccessDTO.WebhookChange request) {
        requireExternal(scope);
        var issued = webhookKeys.generate(mallId, request.accountId(), request.revision());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(success(new MallAccessDTO.WebhookSecret(mallId, issued.version(), issued.secret())));
    }

    /** 原子切换后只使用新签名。 */
    @PostMapping("/{mallId}/webhook-key/activate")
    public Response<Void> activateWebhook(@PathVariable("mallId") String mallId,
            @RequestHeader(OpsMallScope.HEADER) String scope, @RequestBody MallAccessDTO.WebhookChange request) {
        requireExternal(scope);
        webhookKeys.activate(mallId, request.accountId(), request.revision());
        return success(null);
    }

    private void requireExternal(String scope) {
        if (OpsMallScope.parse(scope) != MallScope.EXTERNAL) {
            throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
        }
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
