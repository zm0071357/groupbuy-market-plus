package groupbuy.ops.infrastructure.onboarding;

import groupbuy.ops.domain.onboarding.MallApplication;
import groupbuy.ops.domain.onboarding.MallApplication.Status;
import groupbuy.ops.domain.onboarding.MallApplicationRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** 运营库的商城入驻申请仓储。 */
@Repository
public class MyBatisMallApplicationRepository implements MallApplicationRepository {

    private final MallApplicationDao dao;

    public MyBatisMallApplicationRepository(MallApplicationDao dao) {
        this.dao = dao;
    }

    @Override
    public boolean insert(MallApplication application) {
        try {
            return dao.insert(application) == 1;
        } catch (DuplicateKeyException failure) {
            return false;
        }
    }

    @Override
    public Optional<MallApplication> find(String mallId, String applicantId) {
        return Optional.ofNullable(dao.findByApplicant(mallId, applicantId));
    }

    @Override
    public Optional<MallApplication> find(long id, boolean lock) {
        return Optional.ofNullable(dao.findById(id, lock));
    }

    @Override
    public boolean update(MallApplication application, Status expected) {
        return dao.update(application, expected) == 1;
    }

    @Override
    public List<MallApplication> list(Status status, long afterId, int limit) {
        return dao.list(status, afterId, limit);
    }

    @Override
    public long count(Status status) {
        return dao.count(status);
    }
}
