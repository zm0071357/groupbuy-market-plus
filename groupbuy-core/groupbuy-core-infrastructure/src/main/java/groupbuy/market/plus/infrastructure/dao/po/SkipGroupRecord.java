package groupbuy.market.plus.infrastructure.dao.po;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 与一笔拼团订单绑定的免拼累计或消耗记录。 */
@Getter
@AllArgsConstructor
public class SkipGroupRecord {
    private final String orderId;
    private final String userId;
    private final String source;
    private final String channel;
    private final String state;
    private final String mallId;
    private final String merchantId;

    /** 保留历史来源与渠道下的免拼记录。 */
    public SkipGroupRecord(String orderId, String userId, String source, String channel, String state) {
        this(orderId, userId, source, channel, state, "", "");
    }

    /** 按资格操作读写同一用户账户。 */
    public SkipGroupAccount account() {
        SkipGroupAccount account = new SkipGroupAccount();
        boolean legacy = mallId == null || mallId.isEmpty();
        account.setUserId(userId);
        account.setSource(legacy ? source : "");
        account.setChannel(legacy ? channel : "");
        account.setMallId(legacy ? "" : mallId);
        account.setMerchantId("");
        return account;
    }
}
