package groupbuy.ops.cases.mall.developer.impl;

import groupbuy.ops.cases.mall.developer.IDeveloperMallCollaborationCaseService;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity.InvitationStatus;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** 编排邮箱邀请和负责人交接的确认流程，持锁期间复查业务状态后提交。 */
@Service
@MerchantFeatureComponent
public class DeveloperMallCollaborationCaseService implements IDeveloperMallCollaborationCaseService {
    private final IDeveloperMallRepository repository;
    private final DeveloperMallService malls;

    public DeveloperMallCollaborationCaseService(IDeveloperMallRepository repository, DeveloperMallService malls) {
        this.repository = repository;
        this.malls = malls;
    }

    @Override
    public void acceptInvitation(long accountId, long invitationId) {
        var initial = invitation(invitationId);
        initial.requireRecipient(malls.verifiedEmail(accountId));
        repository.withLockedMall(initial.mallId(), mall -> {
            var current = invitation(invitationId);
            String email = malls.verifiedEmail(accountId);
            current.requireRecipient(email);
            if (current.status() == InvitationStatus.ACCEPTED && repository.findMember(mall.mallId(), accountId).isPresent()) {
                return null;
            }
            repository.acceptInvitation(current.accept(email, Instant.now()), accountId);
            return null;
        });
    }

    @Override
    public void acceptTransfer(long accountId, long transferId) {
        var initial = transfer(transferId);
        initial.requireRecipient(accountId);
        repository.withLockedMall(initial.mallId(), mall -> {
            var current = transfer(transferId);
            var accepted = current.accept(accountId, mall.ownerAccountId());
            if (accepted.status() == current.status()) {
                return null;
            }
            if (accepted.requiresExistingMember()) {
                malls.requireOrdinaryMember(mall, accountId);
            }
            repository.completeTransfer(accepted);
            return null;
        });
    }

    private DeveloperMallInvitationEntity invitation(long id) {
        return repository.findInvitation(id).orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.NOT_FOUND));
    }

    private DeveloperMallTransferEntity transfer(long id) {
        return repository.findTransfer(id).orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.NOT_FOUND));
    }
}
