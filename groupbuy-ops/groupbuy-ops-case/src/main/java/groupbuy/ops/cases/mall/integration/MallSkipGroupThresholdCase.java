package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkipGroupThresholdRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.MallSkipGroupThresholdVO;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

/** 使用已核验的商城运营会话读取和更新免拼设置。 */
@Service
@MerchantFeatureComponent
public class MallSkipGroupThresholdCase {
    private final MallSkipGroupThresholdRepository thresholds;
    private final MallGameplayRepository gameplays;

    public MallSkipGroupThresholdCase(MallSkipGroupThresholdRepository thresholds,
            MallGameplayRepository gameplays) {
        this.thresholds = thresholds;
        this.gameplays = gameplays;
    }

    /** 返回会话所属商城的免拼设置，缺少配置时采用默认设置。 */
    public MallSkipGroupThresholdVO get(MallOperationsSession session) {
        return thresholds.find(session.mallId()).orElse(MallSkipGroupThresholdVO.DEFAULT);
    }

    /** 与活动提交共用商城规则锁，保存免拼开关和门槛。 */
    public MallSkipGroupThresholdVO save(MallOperationsSession session, boolean enabled, int requiredOrders) {
        var threshold = new MallSkipGroupThresholdVO(enabled, requiredOrders);
        String mallId = session.mallId();
        return gameplays.withMallPolicyLock(mallId, () -> {
            thresholds.save(mallId, threshold);
            return threshold;
        });
    }
}
