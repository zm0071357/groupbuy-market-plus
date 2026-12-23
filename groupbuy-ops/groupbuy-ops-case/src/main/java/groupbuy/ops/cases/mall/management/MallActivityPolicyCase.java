package groupbuy.ops.cases.mall.management;

import groupbuy.ops.domain.mall.management.adapter.repository.MallActivityPolicyRepository;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallActivityPolicy;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

import java.util.List;

/** 按已核验的商城运营会话读写商城的活动规则。 */
@Service
@MerchantFeatureComponent
public class MallActivityPolicyCase {
    private final MallActivityPolicyRepository policies;
    private final MallGameplayRepository gameplays;

    public MallActivityPolicyCase(MallActivityPolicyRepository policies, MallGameplayRepository gameplays) {
        this.policies = policies;
        this.gameplays = gameplays;
    }

    /** 返回商城保存的设置，缺少配置时采用默认设置。 */
    public MallActivityPolicy get(MallOperationsSession session) {
        return policies.find(session.mallId()).orElse(MallActivityPolicy.DEFAULT);
    }

    /** 与活动提交共用商城规则锁，保存最新选择。 */
    public MallActivityPolicy save(MallOperationsSession session, List<String> playTypes, List<String> discountStrategies) {
        MallActivityPolicy selected = MallActivityPolicy.parse(playTypes, discountStrategies);
        String mallId = session.mallId();
        return gameplays.withMallPolicyLock(mallId, () -> {
            policies.save(mallId, selected);
            return selected;
        });
    }
}
