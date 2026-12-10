package groupbuy.market.plus.domain.mall.service;

import groupbuy.market.plus.domain.mall.adapter.repository.MallAccessRepository;
import groupbuy.market.plus.domain.mall.model.entity.MallConnectionEntity;
import groupbuy.market.plus.domain.mall.model.valobj.IssuedMallCredentialVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/** 管理商城接入配置，并把有效凭证转换为可信商城身份。 */
@Service
public class MallAccessService {

    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final String TOKEN_PREFIX = "gbm_";
    private static final Pattern ONBOARDING_ID =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern TOKEN = Pattern.compile(TOKEN_PREFIX + "[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();

    @Resource
    private MallAccessRepository repository;

    /** 登记并启用商城，凭证明文只在当前响应返回。 */
    public IssuedMallCredentialVO register(String mallId, String name, String callbackUrl) {
        MallConnectionEntity mall = connection(mallId, name, true, callbackUrl);
        String token = newCredential();
        repository.register(mall, hash(token));
        return new IssuedMallCredentialVO(mallId, token);
    }

    /** 按入驻申请登记并启用商城，结果重放时只确认商城归属和启用状态。 */
    public IssuedMallCredentialVO registerOnboarding(String onboardingId, String mallId, String name,
                                                    String callbackUrl) {
        if (onboardingId == null || !ONBOARDING_ID.matcher(onboardingId).matches()) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        MallConnectionEntity mall = connection(mallId, name, true, callbackUrl);
        MallConnectionEntity existing = repository.findByOnboardingId(onboardingId);
        if (existing != null) {
            return replayOnboarding(existing, mallId);
        }

        String token = newCredential();
        if (repository.registerOnboarding(mall, hash(token), onboardingId)) {
            return new IssuedMallCredentialVO(mallId, token);
        }

        // 登记冲突可能来自同一申请的并发写入，也可能是其他来源已登记同一商城。
        MallConnectionEntity recorded = repository.findByOnboardingId(onboardingId);
        if (recorded == null) throw failure(ResponseCodeEnum.E0054);
        return replayOnboarding(recorded, mallId);
    }

    private IssuedMallCredentialVO replayOnboarding(MallConnectionEntity registered, String mallId) {
        if (registered == null || !mallId.equals(registered.mallId()) || !registered.enabled()) {
            throw failure(ResponseCodeEnum.INDEX_EXCEPTION);
        }
        return new IssuedMallCredentialVO(mallId, null);
    }

    /** 按商城标识分页列出接入配置。 */
    public List<MallConnectionEntity> list(String afterMallId, int limit) {
        if (afterMallId == null || (!afterMallId.isEmpty() && !validMallId(afterMallId)) || limit < 1 || limit > 100) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        return repository.list(afterMallId, limit);
    }

    /** 更新已登记商城的基本信息、接入状态与回调地址。 */
    public void update(String mallId, String name, Boolean enabled, String callbackUrl) {
        MallConnectionEntity mall = connection(mallId, name, enabled, callbackUrl);
        if (!repository.update(mall)) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
    }

    /** 仅更新商城名称及回调地址。 */
    public void updateProfile(String mallId, String name, String callbackUrl) {
        validateProfile(mallId, name, callbackUrl);
        if (!repository.updateProfile(mallId, name.strip(), callbackUrl)) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
    }

    /** 独立改变商城接入状态。 */
    public void updateEnabled(String mallId, Boolean enabled) {
        if (!validMallId(mallId) || enabled == null) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        if (!repository.updateEnabled(mallId, enabled)) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
    }

    /** 轮换商城接入凭证，旧凭证在摘要替换后失效。 */
    public IssuedMallCredentialVO rotateCredential(String mallId) {
        if (!validMallId(mallId)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        String token = newCredential();
        if (!repository.rotateCredential(mallId, hash(token))) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        return new IssuedMallCredentialVO(mallId, token);
    }

    /** 查询商城当下的启用状态与回调配置。 */
    public MallConnectionEntity find(String mallId) {
        if (!validMallId(mallId)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        return repository.findByMallId(mallId);
    }

    /** 识别启用且持有有效凭证的商城。 */
    public String authenticate(String token) {
        if (token == null || !TOKEN.matcher(token).matches()) {
            throw failure(ResponseCodeEnum.E0043);
        }
        String mallId = repository.findActiveMallIdByCredentialHash(hash(token));
        if (mallId == null) {
            throw failure(ResponseCodeEnum.E0043);
        }
        return mallId;
    }

    private MallConnectionEntity connection(String mallId, String name, Boolean enabled, String callbackUrl) {
        validateProfile(mallId, name, callbackUrl);
        if (enabled == null) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        return new MallConnectionEntity(mallId, name.strip(), enabled, callbackUrl);
    }

    private void validateProfile(String mallId, String name, String callbackUrl) {
        if (!validMallId(mallId) || name == null || name.isBlank() || name.length() > 100
                || name.codePoints().anyMatch(Character::isISOControl) || !validCallback(callbackUrl)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    private boolean validMallId(String mallId) {
        return mallId != null && MALL_ID.matcher(mallId).matches();
    }

    private boolean validCallback(String callbackUrl) {
        if (callbackUrl == null || callbackUrl.length() > 2048) {
            return false;
        }
        try {
            URI uri = URI.create(callbackUrl);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getPort() != 0 && uri.getPort() <= 65535 && uri.getRawUserInfo() == null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private String newCredential() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String token) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha256.digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("运行环境缺少 SHA-256", exception);
        }
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
