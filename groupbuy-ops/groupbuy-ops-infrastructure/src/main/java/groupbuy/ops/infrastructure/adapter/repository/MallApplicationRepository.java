package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.adapter.repository.IMallApplicationRepository;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum;
import groupbuy.ops.infrastructure.dao.IMallApplicationDao;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
import groupbuy.ops.infrastructure.dao.po.MallApplicationPO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** 在领域申请与运营入驻表之间显式转换。 */
@Repository
public class MallApplicationRepository implements IMallApplicationRepository {
    @Resource
    private IMallApplicationDao dao;

    @Resource
    private IOpsSystemDao auditDao;

    @Override
    public Optional<MallApplicationEntity> find(long id, String applicantId, boolean lock) {
        return Optional.ofNullable(dao.find(id, applicantId, lock)).map(this::restore);
    }

    /** 持有申请记录的数据库锁，直到领域决策与后续写入完成。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public <T> T withLockedApplication(long id, String applicantId, Function<MallApplicationEntity, T> operation) {
        MallApplicationEntity application = find(id, applicantId, true)
                .orElseThrow(() -> new OpsException(OpsErrorCodeEnum.NOT_FOUND));
        return operation.apply(application);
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

    /** 更新后的状态与审核历史、审计统一提交，任一步失败均回滚。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveReview(MallApplicationEntity application, long expectedVersion, long actorId, String action) {
        update(application, expectedVersion);
        String decision = application.getStatus() == MallApplicationStatusEnum.REJECTED ? "REJECTED" : "APPROVED";
        if (dao.insertReview(application.getId(), application.getVersion(), actorId, decision,
                application.getRejectionReason(), application.getUpdatedAt()) != 1) {
            throw new IllegalStateException("新增商城审核历史失败");
        }
        appendAudit(application.getId(), actorId, action, "SUCCESS");
    }

    /** 记录申请操作的结果，确保审计记录已写入。 */
    @Override
    public void appendAudit(long id, long actorId, String action, String outcome) {
        if (auditDao.appendAudit(actorId, action, Long.toString(id), outcome) != 1) {
            throw new IllegalStateException("新增商城运营审计失败");
        }
    }

    private MallApplicationEntity restore(MallApplicationPO row) {
        var details = new MallApplicationDetailsVO(row.name(), row.callbackUrl(), row.contactName(), row.contactInfo());
        return MallApplicationEntity.builder()
                .id(row.id())
                .registrationId(row.registrationId())
                .applicantId(row.applicantId())
                .submissionKey(row.submissionKey())
                .submissionFingerprint(row.submissionFingerprint())
                .mallId(row.mallId())
                .details(details)
                .status(row.status())
                .rejectionReason(row.rejectionReason())
                .commissionPassed(row.commissionPassed())
                .commissionNote(row.commissionNote())
                .version(row.version())
                .callbackVersion(row.callbackVersion())
                .commissionCallbackVersion(row.commissionCallbackVersion())
                .openingCallbackVersion(row.openingCallbackVersion())
                .createdAt(row.createdAt())
                .updatedAt(row.updatedAt())
                .build();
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
