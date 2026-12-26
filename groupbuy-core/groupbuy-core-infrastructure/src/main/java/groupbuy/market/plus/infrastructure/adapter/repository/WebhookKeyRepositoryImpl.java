package groupbuy.market.plus.infrastructure.adapter.repository;

import groupbuy.market.plus.domain.mall.adapter.repository.WebhookKeyRepository;
import groupbuy.market.plus.infrastructure.dao.WebhookKeyDao;
import groupbuy.market.plus.infrastructure.gateway.WebhookKeyCipher;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 密文写入与操作记录共享同一事务，版本冲突不覆盖其他开发者的结果。 */
@Repository
public class WebhookKeyRepositoryImpl implements WebhookKeyRepository {
    private final WebhookKeyDao dao;
    private final WebhookKeyCipher cipher;

    public WebhookKeyRepositoryImpl(WebhookKeyDao dao, WebhookKeyCipher cipher) {
        this.dao = dao;
        this.cipher = cipher;
    }

    @Override
    public Status status(String mallId) {
        var row = dao.find(mallId);
        return row == null ? null : new Status(row.revision(), row.activeVersion(), row.pending() != null,
                row.activeVersion() == null && cipher.legacyKey(mallId) != null, cipher.ready(),
                row.revision() == 0 ? null : dao.changedAt(mallId, row.revision()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stage(String mallId, long accountId, int revision, byte[] key) {
        String sealed = cipher.encrypt(mallId, revision + 1, key);
        if (dao.stage(mallId, revision, sealed) != 1) throw conflict();
        audit(mallId, accountId, revision + 1, "GENERATE");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void activate(String mallId, long accountId, int revision) {
        var row = dao.find(mallId);
        if (row == null || row.pending() == null || row.revision() != revision) throw conflict();
        // 若主密钥配置错误，保留旧签名并阻止切换。
        cipher.decrypt(mallId, revision, row.pending());
        if (dao.activate(mallId, revision) != 1) throw conflict();
        audit(mallId, accountId, revision + 1, "ACTIVATE");
    }

    @Override
    public byte[] signingKey(String mallId) {
        var row = dao.find(mallId);
        if (row == null || (row.activeVersion() == null && row.active() == null)) return cipher.legacyKey(mallId);
        if (row.active() == null || row.activeVersion() == null) throw new IllegalStateException("回调密钥状态不完整");
        return cipher.decrypt(mallId, row.activeVersion(), row.active());
    }

    private void audit(String mallId, long accountId, int revision, String action) {
        if (dao.audit(mallId, revision, accountId, action) != 1) throw new IllegalStateException("回调密钥操作记录未保存");
    }

    private AppException conflict() {
        return new AppException(ResponseCodeEnum.E0061.getCode(), ResponseCodeEnum.E0061.getInfo());
    }
}
