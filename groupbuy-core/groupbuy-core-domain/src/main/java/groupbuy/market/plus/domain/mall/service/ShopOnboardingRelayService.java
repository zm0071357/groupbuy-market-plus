package groupbuy.market.plus.domain.mall.service;

import groupbuy.market.plus.domain.mall.adapter.port.IShopOnboardingRelayPort;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingDetailsVO;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingRelayResultVO;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

/** 核心商城接入用例，将鉴权后的申请交由开放平台审批。 */
@Service
public class ShopOnboardingRelayService {

    @Resource
    private IShopOnboardingRelayPort relay;

    /** 使用稳定提交键代商铺提交。 */
    public ShopOnboardingRelayResultVO submit(String mallId, String key, ShopOnboardingDetailsVO details) {
        return relay.submit(mallId, key, details);
    }

    /** 查询本商城申请。 */
    public ShopOnboardingRelayResultVO detail(String mallId, long id) {
        return relay.detail(mallId, id);
    }

    /** 保留原申请编号与当前版本补交。 */
    public ShopOnboardingRelayResultVO resubmit(String mallId, long id, ShopOnboardingDetailsVO details) {
        return relay.resubmit(mallId, id, details);
    }
}
