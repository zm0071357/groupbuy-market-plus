package groupbuy.merchant.domain.account.adapter.port;

import java.util.OptionalLong;

/** 签发、解析和撤销商家平台会话。 */
public interface MerchantSessionPort {
    String issue(long accountId);

    OptionalLong accountId(String token);

    void revoke(String token);
}
