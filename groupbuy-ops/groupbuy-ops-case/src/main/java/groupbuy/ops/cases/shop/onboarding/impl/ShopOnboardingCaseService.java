package groupbuy.ops.cases.shop.onboarding.impl;

import groupbuy.ops.cases.shop.onboarding.IShopOnboardingCaseService;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopContactEnrollmentPort;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopMallStatusPort;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopNotificationOutbox;
import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopApplicationRepository;
import groupbuy.ops.domain.shop.onboarding.model.entity.ShopOnboardingApplicationEntity;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationDetailsVO;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationStatusEnum;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopOnboardingPermissionEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/** 编排商城侧提报和平台侧审核、开户及通知登记。 */
@Slf4j
@Service
public class ShopOnboardingCaseService implements IShopOnboardingCaseService {
    private static final Pattern SUBMISSION_KEY = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final Pattern EXTERNAL_SHOP_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

    @Resource private IShopApplicationRepository applications;
    @Resource private IShopMallStatusPort malls;
    @Resource private IShopContactEnrollmentPort enrollment;
    @Resource private IShopNotificationOutbox notifications;

    @Override
    public ShopOnboardingApplicationEntity submit(String mallId, String key, String externalShopId,
                                                   ShopApplicationDetailsVO details) {
        requireMall(mallId);
        if (key == null || !SUBMISSION_KEY.matcher(key).matches()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "缺少有效的提交幂等键");
        }
        if (externalShopId == null || !EXTERNAL_SHOP_ID.matcher(externalShopId).matches()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "商城侧店铺编号无效");
        }
        var submission = applications.findSubmission(mallId, key);
        String fingerprint = fingerprint(externalShopId, details);
        if (submission.isEmpty()) {
            applications.insert(mallId, externalShopId, key, fingerprint, details);
            // 唯一约束可能由同键请求或同店铺的其他键占用，回读原提交以区分两种情况。
            submission = applications.findSubmission(mallId, key);
        }
        var registered = submission.orElseThrow(() -> new OpsException(OpsErrorCodeEnum.CONFLICT,
                "该商城的店铺已有入驻申请，请查询原申请或补交资料"));
        if (!registered.fingerprint().equals(fingerprint)) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "同一幂等键对应的首次提交资料不同");
        }
        return registered.application();
    }

    @Override
    public ShopOnboardingApplicationEntity mallDetail(String mallId, long id) {
        requireMall(mallId);
        return load(id, mallId);
    }

    @Override
    public ShopOnboardingApplicationEntity resubmit(String mallId, long id, long version, ShopApplicationDetailsVO details) {
        requireMall(mallId);
        requireApplicationId(id);
        return applications.withLockedApplication(id, mallId, application -> {
            application.resubmit(version, details);
            applications.updateResubmitted(application, version);
            return application;
        });
    }

    @Override
    public List<ShopOnboardingApplicationEntity> opsList(SessionIdentityVO actor, String status, long afterId, int limit) {
        ShopOnboardingPermissionEnum.LIST.require(actor);
        if (afterId < 0 || limit < 1 || limit > 100) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        return applications.list(ShopApplicationStatusEnum.filter(status), afterId, limit);
    }

    @Override
    public ShopOnboardingApplicationEntity opsDetail(SessionIdentityVO actor, long id) {
        ShopOnboardingPermissionEnum.LIST.require(actor);
        return load(id, null);
    }

    @Override
    public ShopOnboardingApplicationEntity approve(SessionIdentityVO actor, long id, long version) {
        ShopOnboardingPermissionEnum.REVIEW.require(actor);
        ShopOnboardingApplicationEntity pending = load(id, null);
        pending.requirePendingReview(version);
        // 核心商城状态读取在行锁事务之外进行，拿到行锁后再核对申请版本。
        if (!malls.isEnabled(pending.getMallId())) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "所属商城尚未启用，暂无法开户");
        }
        var opened = applications.withLockedApplication(id, null, application -> {
            application.requirePendingReview(version);
            long shopAccountId = applications.createShopAccount(application);
            enrollment.prepareAccess(shopAccountId, application.getDetails().email());
            application.confirmOpening(version, shopAccountId);
            applications.saveReview(application, version, actor.id());
            notifications.recordReview(application);
            return application;
        });
        log.info("商铺入驻审核通过 applicationId={} mallId={} shopAccountId={} reviewerId={}",
                id, opened.getMallId(), opened.getShopAccountId(), actor.id());
        return opened;
    }

    @Override
    public ShopOnboardingApplicationEntity reject(SessionIdentityVO actor, long id, long version, String reason) {
        ShopOnboardingPermissionEnum.REVIEW.require(actor);
        requireApplicationId(id);
        var rejected = applications.withLockedApplication(id, null, application -> {
            application.reject(version, reason);
            applications.saveReview(application, version, actor.id());
            notifications.recordReview(application);
            return application;
        });
        log.info("商铺入驻审核驳回 applicationId={} mallId={} reviewerId={}", id, rejected.getMallId(), actor.id());
        return rejected;
    }

    private ShopOnboardingApplicationEntity load(long id, String mallId) {
        requireApplicationId(id);
        return applications.find(id, mallId).orElseThrow(() -> new OpsException(OpsErrorCodeEnum.NOT_FOUND));
    }

    private static void requireApplicationId(long id) {
        if (id <= 0) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    private static void requireMall(String mallId) {
        if (mallId == null || mallId.isBlank()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "缺少有效的商城标识");
        }
    }

    private static String fingerprint(String externalShopId, ShopApplicationDetailsVO details) {
        // 各字段已拒绝换行，用换行分隔可确保不同字段组合产生不同的摘要输入。
        String input = String.join("\n", externalShopId, details.shopName(), details.phone(), details.email());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("缺少 SHA-256 算法", unavailable);
        }
    }
}
