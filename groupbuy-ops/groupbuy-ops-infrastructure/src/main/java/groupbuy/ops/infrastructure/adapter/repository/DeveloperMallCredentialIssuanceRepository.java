package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallCredentialIssuanceRepository;
import groupbuy.ops.infrastructure.dao.IDeveloperMallCredentialIssuanceDao;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 以数据库时间维护跨请求的商城凭证签发预留。 */
@Repository
public class DeveloperMallCredentialIssuanceRepository implements IDeveloperMallCredentialIssuanceRepository {

    private static final int RESERVATION_SECONDS = 30;
    private final IDeveloperMallCredentialIssuanceDao dao;

    public DeveloperMallCredentialIssuanceRepository(IDeveloperMallCredentialIssuanceDao dao) {
        this.dao = dao;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireAvailable(String mallId) {
        if (dao.lockActiveAttempt(mallId) != null) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "商城凭证签发处理中，请稍后重试");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserve(String mallId, String attemptId) {
        if (dao.reserve(mallId, attemptId, RESERVATION_SECONDS) != 1) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "商城凭证签发预留未建立");
        }
    }

    @Override
    public boolean finish(String mallId, String attemptId) {
        return dao.finish(mallId, attemptId) == 1;
    }
}
