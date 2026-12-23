package groupbuy.ops.cases.mall.catalog;

import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Page;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.domain.mall.catalog.service.MallAudienceTagService;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

/** 按商城运营会话管理标签，并与活动发布共用商城规则锁。 */
@Service
@MerchantFeatureComponent
public class MallOperationsAudienceTagCase {
    private final MallAudienceTagService tags;
    private final MallGameplayRepository gameplay;

    public MallOperationsAudienceTagCase(MallAudienceTagService tags, MallGameplayRepository gameplay) {
        this.tags = tags;
        this.gameplay = gameplay;
    }

    /** 管理页可查看全部标签，选择器仅查看已启用标签。 */
    public Page list(MallOperationsSession session, String keyword, String cursor, int limit, boolean includeDisabled) {
        return tags.list(session.mallId(), keyword, cursor, limit, includeDisabled ? Scope.ALL : Scope.MALL);
    }

    /** 登记商城提供的稳定标签 ID。 */
    public MallAudienceTag create(MallOperationsSession session, String tagId, String name,
                                  boolean enabled, boolean availableToShops) {
        String mallId = session.mallId();
        return gameplay.withMallPolicyLock(mallId, () -> tags.create(mallId, tagId, name, enabled, availableToShops));
    }

    /** 更新本商城标签的名称和可选范围。 */
    public MallAudienceTag edit(MallOperationsSession session, String tagId, String name,
                                boolean enabled, boolean availableToShops) {
        String mallId = session.mallId();
        return gameplay.withMallPolicyLock(mallId, () -> tags.edit(mallId, tagId, name, enabled, availableToShops));
    }
}
