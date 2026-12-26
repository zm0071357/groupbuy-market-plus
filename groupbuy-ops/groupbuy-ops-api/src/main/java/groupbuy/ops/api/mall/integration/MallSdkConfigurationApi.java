package groupbuy.ops.api.mall.integration;

import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 外部开发者的标准路径向导，不提供密钥查询能力。 */
@RequestMapping(DeveloperMallApi.BASE + "/{mallId}/sdk-configuration")
public interface MallSdkConfigurationApi {
    @GetMapping
    ResponseEntity<Response<Snapshot>> get(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String mallId);

    @PostMapping("/preview")
    ResponseEntity<Response<Snapshot>> preview(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String mallId,
                                               @Valid @RequestBody Request request);

    @PutMapping
    ResponseEntity<Response<Snapshot>> apply(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String mallId,
                                             @Valid @RequestBody Request request);

    record Change(@NotNull Boolean bearerEnabled, @NotNull @Pattern(regexp="AUTO|REPLACE") String credentialAction) {}

    /** credentials 仅在提交时出现，键集合严格等于 REPLACE 端点。 */
    record Request(@NotNull @Pattern(regexp="v1") String version,
                   @NotNull @Pattern(regexp="0|[1-9][0-9]{0,18}") String revision,
                   @NotBlank @Size(max=1024) String baseUrl, @NotNull Boolean includeCustomer,
                   @NotNull Boolean enableGlobalBearer, @NotNull @Size(min=4,max=5)
                   Map<@NotBlank @Size(max=32) String,@Valid @NotNull Change> endpoints,
                   @Size(max=5) Map<@NotBlank @Size(max=32) String,@NotNull @Size(min=32,max=512) String> credentials) {
        @Override public String toString() { return "SdkConfigurationRequest[protected]"; }
    }

    record EndpointView(String endpoint, String currentUrl, String proposedUrl, boolean bearerEnabled,
                        boolean credentialConfigured, boolean allowed, boolean effectiveBearer,
                        String credentialAction, List<String> issues) {}
    record Snapshot(String revision, boolean globalEnabled, List<EndpointView> items, boolean canApply,
                    String suggestedCallbackUrl, String template) {}
}
