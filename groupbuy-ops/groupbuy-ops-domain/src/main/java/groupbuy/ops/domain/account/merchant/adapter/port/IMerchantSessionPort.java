package groupbuy.ops.domain.account.merchant.adapter.port;

import java.util.OptionalLong;

/** 签发、解析和撤销商家平台会话。 */
public interface IMerchantSessionPort {
    String issue(long accountId);

    OptionalLong accountId(String token);

    void revoke(String token);
}
