package groupbuy.market.plus.domain.mall.service;

import groupbuy.market.plus.domain.mall.adapter.repository.MallAccessRepository;
import groupbuy.market.plus.domain.mall.model.entity.MallConnectionEntity;
import groupbuy.market.plus.domain.mall.model.valobj.IssuedMallCredentialVO;
import groupbuy.market.plus.types.common.WebhookAddress;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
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
    private static final Pattern ONBOARDING_ID =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    // 兼容仍在使用的历史凭证，轮换后由新摘要替换。
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{32}|gbm_[A-Za-z0-9_-]{43}");
    private static final int MAX_ONBOARDING_ALLOCATION_ATTEMPTS = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    @Resource
    private MallAccessRepository repository;

    /** 登记并启用商城，凭证明文只在当前响应返回。 */
    public IssuedMallCredentialVO register(String mallId, String name) {
        validateProfile(mallId, name);
        MallConnectionEntity mall = new MallConnectionEntity(mallId, name.strip(), true, null);
        String token = newCredential();
        repository.register(mall, hash(token));
        return new IssuedMallCredentialVO(mallId, token);
    }

    /** 按入驻申请登记并启用商城，未传编号时随机分配十位数字，重放时仅返回已登记的编号。 */
    public IssuedMallCredentialVO registerOnboarding(String onboardingId, String mallId, String name,
                                                    String callbackUrl) {
        if (onboardingId == null || !ONBOARDING_ID.matcher(onboardingId).matches()
                || (mallId != null && !validMallId(mallId)) || !validMallName(name)
                || (callbackUrl != null && !WebhookAddress.isValid(callbackUrl))) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        MallConnectionEntity existing = repository.findByOnboardingId(onboardingId);
        if (existing != null) {
            return replayOnboarding(existing, mallId);
        }

        String normalizedName = name.strip();
        int attempts = mallId == null ? MAX_ONBOARDING_ALLOCATION_ATTEMPTS : 1;
        for (int attempt = 0; attempt < attempts; attempt++) {
            String candidate = mallId == null
                    ? Long.toString(RANDOM.nextLong(1_000_000_000L, 10_000_000_000L)) : mallId;
            MallConnectionEntity mall = new MallConnectionEntity(candidate, normalizedName, true, callbackUrl);
            String token = newCredential();
            if (repository.registerOnboarding(mall, hash(token), onboardingId)) {
                return new IssuedMallCredentialVO(candidate, token);
            }

            // 先核对是否为同一申请的并发登记，其他冲突由自动分配流程重新选号。
            MallConnectionEntity recorded = repository.findByOnboardingId(onboardingId);
            if (recorded != null) {
                return replayOnboarding(recorded, mallId);
            }
        }
        if (mallId != null) {
            throw failure(ResponseCodeEnum.E0054);
        }
        throw new AppException(ResponseCodeEnum.UN_ERROR.getCode(), "暂时无法分配商城编号，请使用原申请重试");
    }

    private IssuedMallCredentialVO replayOnboarding(MallConnectionEntity registered, String mallId) {
        if ((mallId != null && !mallId.equals(registered.mallId())) || !registered.enabled()) {
            throw failure(ResponseCodeEnum.INDEX_EXCEPTION);
        }
        return new IssuedMallCredentialVO(registered.mallId(), null);
    }

    /** 按商城标识分页列出接入配置。 */
    public List<MallConnectionEntity> list(String afterMallId, int limit) {
        if (afterMallId == null || (!afterMallId.isEmpty() && !validMallId(afterMallId)) || limit < 1 || limit > 100) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        return repository.list(afterMallId, limit);
    }

    /** 同时更新已登记商城的名称和启用状态。 */
    public void update(String mallId, String name, Boolean enabled) {
        validateProfile(mallId, name);
        if (enabled == null) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        if (!repository.update(mallId, name.strip(), enabled)) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
    }

    /** 仅更新商城名称。 */
    public void updateProfile(String mallId, String name) {
        validateProfile(mallId, name);
        if (!repository.updateProfile(mallId, name.strip())) {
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

    /** 识别已启用且持有有效凭证的商城。 */
    public String authenticate(String token) {
        return authenticate(token, false);
    }

    /** 验证在途交易的商城凭证，接入状态在新增锁单事务中校验。 */
    public String authenticateExistingTrade(String token) {
        return authenticate(token, true);
    }

    private String authenticate(String token, boolean allowDisabled) {
        if (token == null || !TOKEN.matcher(token).matches()) {
            throw failure(ResponseCodeEnum.E0043);
        }
        String digest = hash(token);
        String mallId = allowDisabled ? repository.findMallIdByCredentialHash(digest)
                : repository.findActiveMallIdByCredentialHash(digest);
        if (mallId == null) {
            throw failure(ResponseCodeEnum.E0043);
        }
        return mallId;
    }

    private void validateProfile(String mallId, String name) {
        if (!validMallId(mallId) || !validMallName(name)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    private boolean validMallName(String name) {
        return name != null && !name.isBlank() && name.length() <= 100
                && name.codePoints().noneMatch(Character::isISOControl);
    }

    private boolean validMallId(String mallId) {
        return mallId != null && MALL_ID.matcher(mallId).matches();
    }

    private String newCredential() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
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
