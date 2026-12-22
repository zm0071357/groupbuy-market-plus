package groupbuy.ops.cases.mall.developer;

import groupbuy.ops.domain.mall.developer.adapter.port.IDeveloperInvitationMailPort;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

/** 邀请记录提交后再通知受邀开发者，邮件失败时可重发原邀请。 */
@Service
@MerchantFeatureComponent
public class DeveloperInvitationCaseService {
    @Resource
    private DeveloperMallService malls;
    @Resource
    private IDeveloperInvitationMailPort mail;

    /** 由商城负责人发出按邮箱匹配的协作邀请。 */
    public DeveloperMallInvitationEntity send(long actor, String mallId, String email, List<String> permissions) {
        DeveloperMallInvitationEntity invitation = malls.invite(actor, mallId, email, permissions);
        mail.send(invitation.email(), invitation.mallName());
        return invitation;
    }
}
