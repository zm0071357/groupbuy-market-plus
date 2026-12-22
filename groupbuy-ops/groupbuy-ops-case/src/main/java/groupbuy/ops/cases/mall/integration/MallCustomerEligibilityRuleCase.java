package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerEligibilityRuleRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.MallCustomerEligibilityRuleVO;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Service;

/** 按已核验的商城运营会话读取和保存本商城的老带新门槛。 */
@Service
@MerchantFeatureComponent
public class MallCustomerEligibilityRuleCase {
    private final MallCustomerEligibilityRuleRepository rules;

    public MallCustomerEligibilityRuleCase(MallCustomerEligibilityRuleRepository rules) {
        this.rules = rules;
    }

    /** 读取会话所属商城的门槛，缺少配置时使用历史默认规则。 */
    public MallCustomerEligibilityRuleVO get(MallOperationsSession session) {
        return rules.find(session.mallId()).orElse(MallCustomerEligibilityRuleVO.DEFAULT);
    }

    /** 两项门槛由仓储一次保存，供后续新团使用。 */
    public MallCustomerEligibilityRuleVO save(MallOperationsSession session, int newCustomerDays, int maxCompletedOrders) {
        var rule = new MallCustomerEligibilityRuleVO(newCustomerDays, maxCompletedOrders);
        rules.save(session.mallId(), rule);
        return rule;
    }
}
