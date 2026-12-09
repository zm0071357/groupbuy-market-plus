package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.MallApplicationDTO.Application;
import groupbuy.ops.api.dto.MallApplicationDTO.Progress;
import groupbuy.ops.api.dto.MallApplicationDTO.Resubmit;
import groupbuy.ops.api.dto.MallApplicationDTO.Submit;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetails;

/** 将商城入驻 HTTP 数据形状转换为领域资料和对外视图。 */
final class MallApplicationDtoAssembler {
    private MallApplicationDtoAssembler() {
    }

    static MallApplicationDetails details(Submit request) {
        return new MallApplicationDetails(request.name(), request.callbackUrl(), request.contactName(), request.contactInfo());
    }

    static MallApplicationDetails details(Resubmit request) {
        return new MallApplicationDetails(request.name(), request.callbackUrl(), request.contactName(), request.contactInfo());
    }

    static Progress progress(MallApplicationEntity application) {
        MallApplicationDetails details = application.getDetails();
        return new Progress(application.getId(), application.getMallId(), details.name(), details.callbackUrl(),
                details.contactName(), details.contactInfo(), application.getStatus().name(), application.getRejectionReason(),
                application.isOpeningPending(), application.getCreatedAt(), application.getUpdatedAt(), application.getVersion());
    }

    static Application opsApplication(MallApplicationEntity application) {
        MallApplicationDetails details = application.getDetails();
        Boolean commissionPassed = application.getCommissionCallbackVersion() == null ? null : application.isCommissionPassed();
        return new Application(application.getId(), application.getMallId(), details.name(), details.callbackUrl(),
                details.contactName(), details.contactInfo(), application.getStatus().name(), application.getRejectionReason(),
                commissionPassed, application.getCommissionNote(), application.getCreatedAt(),
                application.getUpdatedAt(), application.getVersion(), application.isOpeningPending());
    }
}
