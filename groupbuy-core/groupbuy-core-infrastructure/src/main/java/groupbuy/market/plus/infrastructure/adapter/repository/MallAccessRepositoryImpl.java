package groupbuy.market.plus.infrastructure.adapter.repository;

import groupbuy.market.plus.domain.mall.adapter.repository.MallAccessRepository;
import groupbuy.market.plus.domain.mall.model.entity.MallConnectionEntity;
import groupbuy.market.plus.infrastructure.dao.MallAccessDao;
import groupbuy.market.plus.infrastructure.dao.po.MallConnection;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import javax.annotation.Resource;
import java.util.List;

/** 用接入配置表持久化商城身份与凭证摘要。 */
@Repository
public class MallAccessRepositoryImpl implements MallAccessRepository {

    @Resource
    private MallAccessDao dao;

    /** 登记商城，唯一约束冲突时返回业务错误。 */
    @Override
    public void register(MallConnectionEntity mall, String credentialHash) {
        try {
            dao.register(toPO(mall), credentialHash);
        } catch (DuplicateKeyException exception) {
            throw conflict();
        }
    }

    /** 独立登记入驻申请，供服务层判断是同一申请重放还是商城标识冲突。 */
    @Override
    public boolean registerOnboarding(MallConnectionEntity mall, String credentialHash, String onboardingId) {
        try {
            return dao.registerOnboarding(toPO(mall), credentialHash, onboardingId) == 1;
        } catch (DuplicateKeyException exception) {
            return false;
        }
    }

    /** 根据入驻申请标识查找核心已持久化的商城。 */
    @Override
    public MallConnectionEntity findByOnboardingId(String onboardingId) {
        MallConnection row = dao.findByOnboardingId(onboardingId);
        return row == null ? null : new MallConnectionEntity(row.mallId(), row.name(), row.enabled(), row.callbackUrl());
    }

    /** 按商城标识读取当前登记资料。 */
    @Override
    public MallConnectionEntity findByMallId(String mallId) {
        MallConnection row = dao.findByMallId(mallId);
        return row == null ? null : new MallConnectionEntity(row.mallId(), row.name(), row.enabled(), row.callbackUrl());
    }

    /** 查询一页接入配置。 */
    @Override
    public List<MallConnectionEntity> list(String afterMallId, int limit) {
        return dao.list(afterMallId, limit).stream().map(row ->
                new MallConnectionEntity(row.mallId(), row.name(), row.enabled(), row.callbackUrl())).toList();
    }

    /** 更新基本配置，凭证摘要沿用原值。 */
    @Override
    public boolean update(String mallId, String name, boolean enabled) {
        return dao.update(mallId, name, enabled) == 1;
    }

    /** 仅修改商城名称。 */
    @Override
    public boolean updateProfile(String mallId, String name) {
        return dao.updateProfile(mallId, name) == 1;
    }

    /** 仅修改商城接入启停状态。 */
    @Override
    public boolean updateEnabled(String mallId, boolean enabled) {
        return dao.updateEnabled(mallId, enabled) == 1;
    }

    /** 替换指定商城的凭证摘要。 */
    @Override
    public boolean rotateCredential(String mallId, String credentialHash) {
        try {
            return dao.rotateCredential(mallId, credentialHash) == 1;
        } catch (DuplicateKeyException exception) {
            throw conflict();
        }
    }

    /** 验证在途交易所用凭证并返回商城归属。 */
    @Override
    public String findMallIdByCredentialHash(String credentialHash) {
        return dao.findMallIdByCredentialHash(credentialHash);
    }

    /** 由启用的接入配置解析商城归属。 */
    @Override
    public String findActiveMallIdByCredentialHash(String credentialHash) {
        return dao.findActiveMallIdByCredentialHash(credentialHash);
    }

    private MallConnection toPO(MallConnectionEntity mall) {
        return new MallConnection(mall.mallId(), mall.name(), mall.enabled(), mall.callbackUrl());
    }

    private AppException conflict() {
        ResponseCodeEnum code = ResponseCodeEnum.INDEX_EXCEPTION;
        return new AppException(code.getCode(), code.getInfo());
    }
}
