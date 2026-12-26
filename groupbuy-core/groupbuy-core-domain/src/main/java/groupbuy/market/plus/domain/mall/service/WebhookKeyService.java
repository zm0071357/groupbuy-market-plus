package groupbuy.market.plus.domain.mall.service;

import groupbuy.market.plus.domain.mall.adapter.repository.WebhookKeyRepository;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;

/** 开放平台商城先生成密钥，待商城完成部署后再启用。 */
@Service
public class WebhookKeyService {
    private final WebhookKeyRepository repository;
    private final SecureRandom random = new SecureRandom();

    public WebhookKeyService(WebhookKeyRepository repository) {
        this.repository = repository;
    }

    /** 不允许跨平台查看，状态中不携带密文或明文。 */
    public WebhookKeyRepository.Status status(String mallId) {
        if (mallId == null || !mallId.matches("[a-z0-9][a-z0-9_-]{0,31}")) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        var status = repository.status(mallId);
        if (status == null) throw failure(ResponseCodeEnum.UPDATE_ZERO);
        return status;
    }

    /** 生成独立随机密钥，仅本次返回 Base64 明文。 */
    public Issued generate(String mallId, Long accountId, Integer revision) {
        check(mallId, accountId, revision, false);
        byte[] key = new byte[32];
        random.nextBytes(key);
        repository.stage(mallId, accountId, revision, key);
        return new Issued(revision + 1, Base64.getEncoder().encodeToString(key));
    }

    /** 仅允许启用已确认的待用版本，重复点击需刷新。 */
    public void activate(String mallId, Long accountId, Integer revision) {
        check(mallId, accountId, revision, true);
        repository.activate(mallId, accountId, revision);
    }

    private void check(String mallId, Long accountId, Integer revision, boolean activating) {
        if (accountId == null || accountId <= 0 || revision == null || revision < 0 || revision == Integer.MAX_VALUE) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        var current = status(mallId);
        if (!current.ready()) throw failure(ResponseCodeEnum.E0062);
        if (current.revision() != revision || (activating && !current.pending())) {
            throw failure(ResponseCodeEnum.E0061);
        }
    }

    private static AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }

    /** 待启用密钥，禁止写入日志。 */
    public record Issued(int version, String secret) {
        @Override
        public String toString() { return "Issued[version=" + version + "]"; }
    }
}
