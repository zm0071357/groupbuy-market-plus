package groupbuy.sdk.client;

import groupbuy.sdk.client.http.HttpTransport;
import groupbuy.sdk.model.*;
import groupbuy.sdk.observe.SdkObserver;
import groupbuy.sdk.protocol.Checks;
import java.io.Closeable;

/** 绑定一个商城的线程安全客户端。仅自行创建的连接池由本客户端关闭。 */
public interface GroupBuyClient extends Closeable {
    static Builder builder() { return new Builder(); }

    /** 查询活动试算结果，不作为实际收款依据。 */
    Trial trial(TrialRequest request);

    /** 开团时绑定整团结果目标。 */
    LockedOrder open(OpenRequest request);
    /** 按指定组队参团。 */
    LockedOrder join(JoinRequest request);
    /** 仅凭邀请码参团。 */
    LockedOrder joinByInvite(InviteJoinRequest request);
    /** 核实收款后按渠道原始时间确认，禁止替商城收款。 */
    PaymentResult confirmPayment(PaymentRequest request);
    /** 查询原单状态。 */
    OrderSnapshot getOrder(OrderQuery request);

    /** 拼团侧退单，资金由商城核对。 */
    RefundResult refund(RefundRequest request);
    /** 回报已完成的整单退款。 */
    void reportRefund(RefundReport request);
    /** 读取团状态，区分锁单与已付款人数。 */
    TeamProgress getTeam(TeamQuery request);
    /** 取团员的有效邀请码。 */
    Invite createInvite(InviteRequest request);
    /** 查询商城维度的免拼余额。 */
    SkipBalance getSkipBalance(BalanceQuery request);
    /** 对原已付款订单申请免拼。 */
    SkipResult useSkip(SkipRequest request);

    /** 申请一次性的商城运营或店铺工作区跳转。 */
    Launch launch(LaunchRequest request);
    /** 分页查询人群标签。 */
    TagPage listTags(TagQuery query);

    /** 应用启动时配置，不接受消费者传入的凭证和目标地址。 */
    final class Builder {
        String mallId, apiKey, base, callback;
        int reads = 2, writes = 1, budget = 8000;
        HttpTransport transport;
        SdkObserver observer = (operation, id, attempts, result, millis) -> {};

        public Builder mallId(String id) { mallId = Checks.mall(id); return this; }
        public Builder apiKey(String key) { apiKey = key; return this; }
        public Builder platformBaseUrl(String url) { base = Checks.https(url, 2048, true); return this; }
        public Builder callbackUrl(String url) { callback = Checks.https(url, 2048, false); return this; }
        public Builder transport(HttpTransport value) { transport = value; return this; }
        public Builder observer(SdkObserver value) { observer = value; return this; }
        public Builder readAttempts(int value) { reads = value; return this; }
        public Builder writeAttempts(int value) { writes = value; return this; }
        public Builder budgetMillis(int value) { budget = value; return this; }
        public GroupBuyClient build() {
            Checks.mall(mallId);
            Checks.require(base != null && apiKey != null && apiKey.matches("[A-Za-z0-9._~+/-]+=*"), "平台地址及接口密钥");
            Checks.require(reads >= 1 && reads <= 2 && writes >= 1 && writes <= 2
                    && budget > 0 && budget <= 60000 && observer != null, "客户端调用策略");
            return new DefaultGroupBuyClient(this);
        }
    }
}
