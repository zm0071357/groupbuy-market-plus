package groupbuy.sdk.server.provider;

import groupbuy.sdk.model.*;

/** 返回用户资料，由平台计算资格。 */
public interface CustomerEligibilityProvider {
    CustomerProfile find(CustomerQuery query);
}
