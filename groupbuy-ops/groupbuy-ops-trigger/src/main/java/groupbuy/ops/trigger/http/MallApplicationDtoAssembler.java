package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.MallApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.ProgressResponseDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.ResubmitRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.SubmitRequestDTO;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;

/** 将商城入驻 HTTP 数据形状转换为领域资料和对外视图。 */
final class MallApplicationDtoAssembler {
    private MallApplicationDtoAssembler() {
    }

    static MallApplicationDetailsVO details(SubmitRequestDTO request) {
        return new MallApplicationDetailsVO(request.name(), request.callbackUrl(), request.contactName(), request.contactInfo());
    }

    static MallApplicationDetailsVO details(ResubmitRequestDTO request) {
        return new MallApplicationDetailsVO(request.name(), request.callbackUrl(), request.contactName(), request.contactInfo());
    }

    static ProgressResponseDTO progress(MallApplicationEntity application) {
        MallApplicationDetailsVO details = application.getDetails();
        return new ProgressResponseDTO(application.getId(), application.getMallId(), details.name(), details.callbackUrl(),
                details.contactName(), details.contactInfo(), application.getStatus().name(), application.getRejectionReason(),
                application.isOpeningPending(), application.getCreatedAt(), application.getUpdatedAt(), application.getVersion());
    }

    static ApplicationResponseDTO opsApplication(MallApplicationEntity application) {
        MallApplicationDetailsVO details = application.getDetails();
        Boolean commissionPassed = application.getCommissionCallbackVersion() == null ? null : application.isCommissionPassed();
        return new ApplicationResponseDTO(application.getId(), application.getMallId(), details.name(), details.callbackUrl(),
                details.contactName(), details.contactInfo(), application.getStatus().name(), application.getRejectionReason(),
                commissionPassed, application.getCommissionNote(), application.getCreatedAt(),
                application.getUpdatedAt(), application.getVersion(), application.isOpeningPending());
    }
}
