package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.adapter.repository.IMallApplicationRepository;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum;
import groupbuy.ops.infrastructure.dao.IMallApplicationDao;
import groupbuy.ops.infrastructure.dao.po.MallApplicationPO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** 在领域申请与运营入驻表之间显式转换。 */
@Repository
public class MallApplicationRepository implements IMallApplicationRepository {
    @Resource private IMallApplicationDao dao;

    @Override
    public Optional<MallApplicationEntity> find(long id, String applicantId, boolean lock) {
        return Optional.ofNullable(dao.find(id, applicantId, lock)).map(this::restore);
    }

    @Override
    public Optional<MallApplicationEntity> findSubmission(String applicantId, String submissionKey) {
        return Optional.ofNullable(dao.findSubmission(applicantId, submissionKey)).map(this::restore);
    }

    @Override
    public List<MallApplicationEntity> list(String applicantId, MallApplicationStatusEnum status, long afterId, int limit) {
        return dao.list(applicantId, status, afterId, limit).stream().map(this::restore).toList();
    }

    @Override
    public boolean insert(MallApplicationEntity application) {
        try {
            return dao.insert(persist(application)) == 1;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    @Override
    public void update(MallApplicationEntity application, long expectedVersion) {
        if (dao.update(persist(application), expectedVersion) != 1) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "申请资料已变更，请刷新后重试");
        }
    }

    @Override
    public void appendReview(MallApplicationEntity application, long reviewerId) {
        String decision = application.getStatus() == MallApplicationStatusEnum.REJECTED ? "REJECTED" : "APPROVED";
        dao.insertReview(application.getId(), application.getVersion(), reviewerId, decision,
                application.getRejectionReason(), application.getUpdatedAt());
    }

    private MallApplicationEntity restore(MallApplicationPO row) {
        var details = new MallApplicationDetailsVO(row.name(), row.callbackUrl(), row.contactName(), row.contactInfo());
        return new MallApplicationEntity(row.id(), row.registrationId(), row.applicantId(), row.submissionKey(),
                row.submissionFingerprint(), row.mallId(), details, row.status(), row.rejectionReason(),
                row.commissionPassed(), row.commissionNote(), row.version(), row.callbackVersion(),
                row.commissionCallbackVersion(), row.openingCallbackVersion(), row.createdAt(), row.updatedAt());
    }

    private MallApplicationPO persist(MallApplicationEntity application) {
        MallApplicationDetailsVO details = application.getDetails();
        return new MallApplicationPO(application.getId(), application.getRegistrationId(), application.getApplicantId(),
                application.getSubmissionKey(), application.getSubmissionFingerprint(), application.getMallId(),
                details.name(), details.callbackUrl(), details.contactName(), details.contactInfo(),
                application.getStatus(), application.getRejectionReason(), application.isCommissionPassed(),
                application.getCommissionNote(), application.getVersion(), application.getCallbackVersion(),
                application.getCommissionCallbackVersion(), application.getOpeningCallbackVersion(),
                application.getCreatedAt(), application.getUpdatedAt());
    }
}
