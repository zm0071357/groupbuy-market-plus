package groupbuy.ops.cases.shop.onboarding.impl;

import groupbuy.ops.cases.shop.onboarding.IShopMembershipCaseService;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.account.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopContactProofPort;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopContactProofPort.Purpose;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopMallStatusPort;
import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopContactRepository;
import groupbuy.ops.domain.shop.onboarding.model.valobj.AuthorizedShopVO;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopMembershipStatusEnum;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

import static groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum.MERCHANT;
import static groupbuy.ops.domain.shop.onboarding.model.valobj.ShopMembershipStatusEnum.ACTIVE;
import static groupbuy.ops.domain.shop.onboarding.model.valobj.ShopMembershipStatusEnum.PENDING_CONFIRMATION;

/** 按当前商铺授权和商城启用状态保护商铺工作区。 */
@MerchantFeatureComponent
@Service
public class ShopMembershipCaseService implements IShopMembershipCaseService {

    private static final int PAGE_SIZE = 100;

    @Resource
    private IShopContactRepository contacts;
    @Resource
    private IShopContactProofPort proofs;
    @Resource
    private IPlatformLoginRepository identities;
    @Resource
    private IShopMallStatusPort malls;

    @Override
    public Page listActive(MerchantIdentityVO actor, long after) {
        return list(actor.accountId(), ACTIVE, after);
    }

    @Override
    public Page listPending(MerchantIdentityVO actor, long after) {
        return list(actor.accountId(), PENDING_CONFIRMATION, after);
    }

    @Override
    public AuthorizedShopVO requireActiveShop(MerchantIdentityVO actor, long shopAccountId) {
        return requireEnabledShop(actor.accountId(), shopAccountId, ACTIVE);
    }

    @Override
    public AuthorizedShopVO accept(MerchantIdentityVO actor, long shopAccountId, String proofToken) {
        var proof = proofs.find(Purpose.GRANT_CONFIRMATION, proofToken)
                .filter(candidate -> candidate.accountId() == actor.accountId())
                .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.EMAIL_PROOF_REQUIRED));
        var identity = identities.findByAccount(MERCHANT, actor.accountId()).orElse(null);
        if (identity == null || !proof.email().equals(identity.verifiedEmail())) {
            throw new MerchantException(MerchantErrorCodeEnum.EMAIL_PROOF_REQUIRED);
        }
        AuthorizedShopVO shop = requireEnabledShop(actor.accountId(), shopAccountId, PENDING_CONFIRMATION);
        if (!contacts.confirm(actor.accountId(), shopAccountId)) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "商铺授权状态已变化，请刷新后重试");
        }
        return shop;
    }

    private Page list(long accountId, ShopMembershipStatusEnum status, long after) {
        var rows = contacts.list(accountId, status, after, PAGE_SIZE + 1);
        Long nextAfter = rows.size() > PAGE_SIZE ? rows.get(PAGE_SIZE - 1).shopAccountId() : null;
        Map<String, Boolean> enabledMalls = new HashMap<>();
        var items = rows.stream().limit(PAGE_SIZE)
                .filter(shop -> enabledMalls.computeIfAbsent(shop.mallId(), this::isMallEnabled))
                .toList();
        return new Page(items, nextAfter);
    }

    private AuthorizedShopVO requireEnabledShop(long accountId, long shopAccountId, ShopMembershipStatusEnum status) {
        var shop = contacts.find(accountId, shopAccountId, status)
                .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.NOT_FOUND));
        if (!isMallEnabled(shop.mallId())) {
            throw new MerchantException(MerchantErrorCodeEnum.FORBIDDEN, "所属商城已停用");
        }
        return shop;
    }

    private boolean isMallEnabled(String mallId) {
        try {
            return malls.isEnabled(mallId);
        } catch (OpsException failure) {
            if (failure.getError() == OpsErrorCodeEnum.CORE_UNAVAILABLE) {
                throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "暂时无法确认所属商城状态，请稍后重试");
            }
            throw failure;
        }
    }
}
