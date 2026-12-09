package groupbuy.ops.trigger.http;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.api.dto.MerchantOnboardingDTO.ApplicationRequestDTO;
import groupbuy.ops.api.dto.MerchantOnboardingDTO.ApplicationResponseDTO;
import groupbuy.ops.api.dto.MerchantOnboardingDTO.CallbackRequestDTO;
import groupbuy.ops.api.dto.MerchantOnboardingDTO.ResubmitRequestDTO;
import groupbuy.ops.api.onboarding.MerchantOnboardingApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.IMerchantOnboardingCaseService;
import groupbuy.ops.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;
import jakarta.annotation.Resource;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** 商城开发者办理本人入驻申请的 HTTP 入口。 */
@MerchantFeatureComponent
@RestController
@MerchantApiEndpoint
public class MerchantOnboardingController implements MerchantOnboardingApi {

    @Resource
    private IMerchantOnboardingCaseService onboarding;

    @Override
    public Response<ApplicationResponseDTO> submit(String submissionId, ApplicationRequestDTO request,
                                                    BindingResult validation) {
        long applicantId = applicantId();
        requireValid(validation, "name", "callbackUrl", "contactName", "contactInfo");
        var details = new ApplicationDetailsVO(request.name(), request.callbackUrl(), request.contactName(), request.contactInfo());
        return Response.success(response(onboarding.submit(applicantId, submissionUuid(submissionId), details)));
    }

    @Override
    public Response<List<ApplicationResponseDTO>> list(long afterId, int limit) {
        long applicantId = applicantId();
        if (afterId < 0 || limit < 1 || limit > 100) {
            throw invalid("分页参数不正确");
        }
        return Response.success(onboarding.list(applicantId, afterId, limit).stream()
                .map(MerchantOnboardingController::response).toList());
    }

    @Override
    public Response<ApplicationResponseDTO> detail(long id) {
        long applicantId = applicantId();
        requireApplicationId(id);
        return Response.success(response(onboarding.detail(applicantId, id)));
    }

    @Override
    public Response<ApplicationResponseDTO> resubmit(long id, ResubmitRequestDTO request, BindingResult validation) {
        long applicantId = applicantId();
        requireApplicationId(id);
        requireValid(validation, "version", "name", "callbackUrl", "contactName", "contactInfo");
        var details = new ApplicationDetailsVO(request.name(), request.callbackUrl(), request.contactName(), request.contactInfo());
        return Response.success(response(onboarding.resubmit(applicantId, id, request.version(), details)));
    }

    @Override
    public Response<ApplicationResponseDTO> updateCallback(long id, CallbackRequestDTO request, BindingResult validation) {
        long applicantId = applicantId();
        requireApplicationId(id);
        requireValid(validation, "version", "callbackUrl");
        return Response.success(response(onboarding.updateCallback(applicantId, id, request.version(), request.callbackUrl())));
    }

    private long applicantId() {
        return onboarding.requireApplicant(MerchantSessionInterceptor.requireIdentity());
    }

    private static void requireApplicationId(long id) {
        if (id <= 0) {
            throw invalid("申请编号不正确");
        }
    }

    private static UUID submissionUuid(String id) {
        try {
            if (id != null && id.length() == 36) {
                UUID uuid = UUID.fromString(id);
                if (uuid.toString().equalsIgnoreCase(id)) {
                    return uuid;
                }
            }
        } catch (IllegalArgumentException ignored) {
            // 页面提交标识必须采用 UUID 的标准格式，避免生成另一条幂等映射。
        }
        throw invalid("提交标识不正确");
    }

    private static void requireValid(BindingResult validation, String... fields) {
        // 按原有顺序返回字段错误，调用方仍可根据公开提示定位输入。
        for (String field : fields) {
            var error = validation.getFieldError(field);
            if (error != null) {
                throw invalid(error.getDefaultMessage());
            }
        }
        if (validation.hasErrors()) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    private static MerchantException invalid(String message) {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, message);
    }

    private static ApplicationResponseDTO response(MallApplicationEntity row) {
        MallApplicationDetailsVO details = row.getDetails();
        return new ApplicationResponseDTO(row.getId(), row.getMallId(), details.name(), details.callbackUrl(),
                details.contactName(), details.contactInfo(), row.getStatus().name(), row.getRejectionReason(),
                row.isOpeningPending(), row.getCreatedAt().toString(), row.getUpdatedAt().toString(), row.getVersion());
    }
}
