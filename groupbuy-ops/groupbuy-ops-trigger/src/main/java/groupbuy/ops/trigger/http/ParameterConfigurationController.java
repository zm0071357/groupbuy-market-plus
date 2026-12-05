package groupbuy.ops.trigger.http;

import cn.dev33.satoken.annotation.SaCheckPermission;
import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.ParameterConfigurationDTO.CredentialResponse;
import groupbuy.ops.api.dto.ParameterConfigurationDTO.MallResponse;
import groupbuy.ops.api.dto.ParameterConfigurationDTO.ParameterResponse;
import groupbuy.ops.api.dto.ParameterConfigurationDTO.RegisterMall;
import groupbuy.ops.api.dto.ParameterConfigurationDTO.SetMallEnabled;
import groupbuy.ops.api.dto.ParameterConfigurationDTO.UpdateMallProfile;
import groupbuy.ops.api.dto.ParameterConfigurationDTO.UpdateParameter;
import groupbuy.ops.domain.configuration.service.ParameterConfigurationService;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Credential;
import groupbuy.ops.domain.system.SessionIdentity;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

import static groupbuy.ops.domain.configuration.service.ParameterConfigurationService.DCC_LIST;
import static groupbuy.ops.domain.configuration.service.ParameterConfigurationService.DCC_UPDATE;
import static groupbuy.ops.domain.configuration.service.ParameterConfigurationService.MALL_ENABLE;
import static groupbuy.ops.domain.configuration.service.ParameterConfigurationService.MALL_LIST;
import static groupbuy.ops.domain.configuration.service.ParameterConfigurationService.MALL_REGISTER;
import static groupbuy.ops.domain.configuration.service.ParameterConfigurationService.MALL_ROTATE_CREDENTIAL;
import static groupbuy.ops.domain.configuration.service.ParameterConfigurationService.MALL_UPDATE;

/** 运营参数配置 HTTP 入口。 */
@RestController
@RequestMapping(OpsWebSecurityConfig.API_BASE + "/config")
public class ParameterConfigurationController {

    private final ParameterConfigurationService service;

    public ParameterConfigurationController(ParameterConfigurationService service) {
        this.service = service;
    }

    /** 按商城号分页查询商城接入配置。 */
    @SaCheckPermission(MALL_LIST)
    @GetMapping("/malls")
    public OpsResponse<List<MallResponse>> malls(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
            @RequestParam(defaultValue = "") String afterMallId,
            @RequestParam(defaultValue = "20") int limit) {
        return OpsResponse.success(service.listMalls(actor.id(), afterMallId, limit).stream()
                .map(mall -> new MallResponse(mall.mallId(), mall.name(), mall.enabled(), mall.callbackUrl()))
                .toList());
    }

    /** 登记新商城并返回本次凭证。 */
    @SaCheckPermission(MALL_REGISTER)
    @PostMapping("/malls")
    public ResponseEntity<OpsResponse<CredentialResponse>> registerMall(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
            @Valid @RequestBody RegisterMall request) {
        return credential(service.registerMall(actor.id(), request.mallId(), request.name(), request.callbackUrl()));
    }

    /** 修改商城名称与回调地址。 */
    @SaCheckPermission(MALL_UPDATE)
    @PutMapping("/malls/{mallId}/profile")
    public OpsResponse<Void> updateMallProfile(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
            @PathVariable String mallId, @Valid @RequestBody UpdateMallProfile request) {
        service.updateMallProfile(actor.id(), mallId, request.name(), request.callbackUrl());
        return OpsResponse.success(null);
    }

    /** 设置商城接入状态。 */
    @SaCheckPermission(MALL_ENABLE)
    @PutMapping("/malls/{mallId}/enabled")
    public OpsResponse<Void> setMallEnabled(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
            @PathVariable String mallId, @Valid @RequestBody SetMallEnabled request) {
        service.setMallEnabled(actor.id(), mallId, request.enabled());
        return OpsResponse.success(null);
    }

    /** 轮换商城接入凭证。 */
    @SaCheckPermission(MALL_ROTATE_CREDENTIAL)
    @PostMapping("/malls/{mallId}/rotate-credential")
    public ResponseEntity<OpsResponse<CredentialResponse>> rotateMallCredential(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
            @PathVariable String mallId) {
        return credential(service.rotateMallCredential(actor.id(), mallId));
    }

    /** 查询核心服务的当前全局配置。 */
    @SaCheckPermission(DCC_LIST)
    @GetMapping("/dcc")
    public OpsResponse<List<ParameterResponse>> parameters(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor) {
        return OpsResponse.success(service.listParameters(actor.id()).stream()
                .map(parameter -> new ParameterResponse(parameter.key(), parameter.value()))
                .toList());
    }

    /** 保存指定全局参数。 */
    @SaCheckPermission(DCC_UPDATE)
    @PutMapping("/dcc/{key}")
    public OpsResponse<ParameterResponse> updateParameter(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
            @PathVariable String key, @Valid @RequestBody UpdateParameter request) {
        var parameter = service.updateParameter(actor.id(), key, request.value());
        return OpsResponse.success(new ParameterResponse(parameter.key(), parameter.value()));
    }

    private ResponseEntity<OpsResponse<CredentialResponse>> credential(Credential issued) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(OpsResponse.success(new CredentialResponse(issued.mallId(), issued.token())));
    }
}
