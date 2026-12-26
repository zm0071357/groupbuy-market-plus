package groupbuy.sdk.client;

import groupbuy.sdk.client.http.*;
import groupbuy.sdk.model.*;
import groupbuy.sdk.protocol.JsonCodec;
import groupbuy.sdk.error.GroupBuyException;
import groupbuy.sdk.observe.SdkObserver;
import java.io.*;
import java.net.URI;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import static groupbuy.sdk.error.GroupBuyException.Kind.*;
import static groupbuy.sdk.error.GroupBuyException.Outcome.*;
import static groupbuy.sdk.error.GroupBuyException.NextAction.*;
import static groupbuy.sdk.protocol.Checks.*;

/** 方法按业务语义选择重试策略，HTTP 层本身只发一次。 */
final class DefaultGroupBuyClient implements GroupBuyClient {
    private final String base, authorization, callback;
    private final int reads, writes, budget;
    private final HttpTransport transport;
    private final ApacheHttpTransport owned;
    private final SdkObserver observer;

    DefaultGroupBuyClient(Builder b) {
        base = b.base;
        authorization = "Bearer " + b.apiKey;
        callback = b.callback;
        reads = b.reads;
        writes = b.writes;
        budget = b.budget;
        owned = b.transport == null ? new ApacheHttpTransport() : null;
        transport = owned == null ? b.transport : owned;
        observer = b.observer;
    }

    @Override public void close() throws IOException { if (owned != null) owned.close(); }

    @Override public Trial trial(TrialRequest request) {
        shop(request.getMerchantId());
        shortId(request.getUserId(), "userId");
        shortId(request.getGoodsId(), "goodsId");
        return send(Operation.TRIAL, "/index/calc", request, Trial.class);
    }

    @Override public LockedOrder open(OpenRequest q) {
        lockFields(q.getMerchantId(), q.getUserId(), q.getGoodsId(), q.getActivityId(), q.getOutTradeNo());
        String url = q.getTeamResultCallbackUrl() == null ? callback : q.getTeamResultCallbackUrl();
        OpenRequest snapshot = new OpenRequest(q.getMerchantId(), q.getUserId(), q.getGoodsId(), q.getActivityId(),
                q.getOutTradeNo(), q.getTierId(), https(url, 2048, false),q.getTrialRequestId());
        return send(Operation.LOCK, "/trade/lock_order", snapshot, LockedOrder.class);
    }

    @Override public LockedOrder join(JoinRequest q) {
        lockFields(q.getMerchantId(), q.getUserId(), q.getGoodsId(), q.getActivityId(), q.getOutTradeNo());
        shortId(q.getTeamId(), "teamId");
        return send(Operation.LOCK, "/trade/lock_order", q, LockedOrder.class);
    }

    @Override public LockedOrder joinByInvite(InviteJoinRequest q) {
        lockFields(q.getMerchantId(), q.getUserId(), q.getGoodsId(), q.getActivityId(), q.getOutTradeNo());
        shortId(q.getInviteId(), "inviteId");
        return send(Operation.LOCK, "/trade/lock_order", q, LockedOrder.class);
    }

    private void lockFields(String merchant, String user, String goods, Long activity, String number) {
        orderFields(merchant, user, number);
        shortId(goods, "goodsId");
        require(activity != null, "activityId");
    }

    private void orderFields(String merchant, String user, String number) {
        shop(merchant);
        shortId(user, "userId");
        order(number);
    }

    @Override public PaymentResult confirmPayment(PaymentRequest q) {
        orderFields(q.getMerchantId(), q.getUserId(), q.getOutTradeNo());
        require(q.getOutTradeNoPayTime() != null, "outTradeNoPayTime");
        PaymentRequest exact = new PaymentRequest(q.getMerchantId(), q.getUserId(), q.getOutTradeNo(),
                q.getOutTradeNoPayTime().truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
        return send(Operation.PAYMENT, "/trade/settle_order", exact, PaymentResult.class);
    }

    @Override public OrderSnapshot getOrder(OrderQuery q) {
        shop(q.getMerchantId());
        return send(Operation.ORDER, "/trade/orders/" + order(q.getOutTradeNo())
                + "?merchantId=" + encode(q.getMerchantId()), null, OrderSnapshot.class);
    }

    private String encode(String value) {
        try { return java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20"); }
        catch (UnsupportedEncodingException impossible) { throw new IllegalStateException(impossible); }
    }

    @Override public RefundResult refund(RefundRequest q) {
        orderFields(q.getMerchantId(), q.getUserId(), q.getOutTradeNo());
        return send(Operation.REFUND, "/trade/refund_order", q, RefundResult.class);
    }

    @Override public void reportRefund(RefundReport q) {
        shop(q.getMerchantId());
        order(q.getOutTradeNo());
        if (q.getRefundRequestId() != null) id(q.getRefundRequestId(), 64, "refundRequestId");
        if ("SUCCEEDED".equals(q.getStatus())) {
            id(q.getOutRefundNo(), 64, "outRefundNo");
            require(q.getCompletedAt() != null && !q.getCompletedAt().isBefore(java.time.Instant.EPOCH), "completedAt");
        } else {
            require("FAILED".equals(q.getStatus()) && q.getRefundRequestId() != null
                    && q.getOutRefundNo() == null && q.getCompletedAt() == null, "历史退款请求");
        }
        send(Operation.REPORT, "/trade/refund_result", q, Void.class);
    }

    @Override public TeamProgress getTeam(TeamQuery q) {
        shop(q.getMerchantId());
        shortId(q.getTeamId(), "teamId");
        require(!".".equals(q.getTeamId()) && !"..".equals(q.getTeamId()) && !q.getTeamId().contains("/")
                && !q.getTeamId().contains("\\"), "teamId");
        return send(Operation.TEAM, "/trade/team_progress/" + encode(q.getTeamId())
                + "?merchantId=" + encode(q.getMerchantId()), null, TeamProgress.class);
    }

    @Override public Invite createInvite(InviteRequest q) {
        shop(q.getMerchantId());
        shortId(q.getUserId(), "userId");
        shortId(q.getTeamId(), "teamId");
        return send(Operation.INVITE, "/trade/invite", q, Invite.class);
    }

    @Override public SkipBalance getSkipBalance(BalanceQuery q) {
        shortId(q.getUserId(), "userId");
        return send(Operation.BALANCE, "/trade/skip_group/balance?userId=" + encode(q.getUserId()), null, SkipBalance.class);
    }

    @Override public SkipResult useSkip(SkipRequest q) {
        orderFields(q.getMerchantId(), q.getUserId(), q.getOutTradeNo());
        return send(Operation.SKIP, "/trade/skip_group", q, SkipResult.class);
    }

    @Override public Launch launch(LaunchRequest q) {
        id(q.getOperatorId(), 128, "operatorId");
        id(q.getMallSessionId(), 128, "mallSessionId");
        if ("MALL_OPERATIONS".equals(q.getScope())) require(q.getExternalShopId() == null, "externalShopId");
        else {
            require(q.getScope() == null || "SHOP".equals(q.getScope()), "scope");
            shop(q.getExternalShopId());
        }
        return send(Operation.LAUNCH, "/open/v1/group-buy/shop-sso/launches", q, Launch.class);
    }

    @Override public TagPage listTags(TagQuery q) {
        int limit = q.getLimit() == null ? 20 : q.getLimit();
        require(limit > 0 && limit <= 100, "limit");
        StringBuilder path = new StringBuilder("/open/v1/group-buy/audience-tags?limit=").append(limit);
        String keyword = q.getKeyword();
        if (keyword != null) {
            require(keyword.codePointCount(0, keyword.length()) <= 128
                    && keyword.codePoints().noneMatch(Character::isISOControl), "keyword");
            path.append("&keyword=").append(encode(keyword));
        }
        if (q.getCursor() != null) {
            require(q.getCursor().matches("[0-9]{1,19}")
                    && new java.math.BigInteger(q.getCursor()).bitLength() < 64, "cursor");
            path.append("&cursor=").append(q.getCursor());
        }
        return send(Operation.TAGS, path.toString(), null, TagPage.class);
    }

    private void shop(String value) { id(value, 128, "merchantId"); }
    private void shortId(String value, String field) { require(id(value, 32, field).length() <= 32, field); }

    private enum Operation {
        LOCK("POST", false, true), PAYMENT("POST", false, true), ORDER("GET", true, false),
        REFUND("POST", false, false), REPORT("POST", false, true), TEAM("POST", true, false),
        INVITE("POST", false, false), BALANCE("GET", true, false), SKIP("POST", false, false),
        LAUNCH("POST", false, false), TAGS("GET", true, false),
        TRIAL("POST", true, false);
        final String method;
        final boolean read, replay;
        Operation(String method, boolean read, boolean replay) {
            this.method = method;
            this.read = read;
            this.replay = replay;
        }
    }

    private <T> T send(Operation op, String path, Object input, Class<T> type) {
        URI uri = URI.create(base + path);
        byte[] bytes = input == null ? null : JsonCodec.write(input);
        String requestId = UUID.randomUUID().toString();
        long start = System.nanoTime();
        int max = op.read ? reads : op.replay ? writes : 1;
        int attempts = 0, status = 0;
        String code = "TRANSPORT";
        boolean unreadable = false;
        try {
            while (attempts < max) {
                int left = budget - elapsed(start);
                if (left <= 0 || Thread.currentThread().isInterrupted()) break;
                attempts++;
                status = 0;
                code = "TRANSPORT";
                HttpResponse response;
                try {
                    response = transport.execute(new HttpRequest(op.method, uri, authorization, bytes, left));
                } catch (IOException failure) {
                    if (attempts < max && pause(start)) continue;
                    break;
                }
                status = response.getStatus();
                byte[] raw = response.getBody();
                String returned = null;
                if (raw.length <= 2097152) {
                    try { returned = JsonCodec.read(raw).path("code").textValue(); }
                    catch (IOException invalid) { /* 无效正文按响应状态分类。 */ }
                }
                if (returned != null && returned.matches("[A-Za-z0-9_-]{1,80}")) code = returned;
                else code = "INVALID_RESPONSE";
                if (status == 401 && !"MALL_LOGIN_INVALID".equals(code) || "E0043".equals(code)) {
                    throw new GroupBuyException(CONFIGURATION, op.name(), status, code, requestId,
                            attempts, REJECTED, FIX_CONFIGURATION);
                }
                boolean temporary = status == 502 || status == 503 || status == 504;
                boolean processing = "E0031".equals(code);
                if ((temporary || processing) && attempts < max && pause(start)) continue;
                if (processing || status >= 500 || "0001".equals(code)) break;
                if (!"0000".equals(code) && !"INVALID_RESPONSE".equals(code)) {
                    throw new GroupBuyException(BUSINESS, op.name(), status, code, requestId,
                            attempts, REJECTED, "E0059".equals(code) ? RETRY_LATER : NONE);
                }
                if (status == (op == Operation.LAUNCH ? 201 : 200) && "0000".equals(code)) {
                    try {
                        if (type == Void.class) return null;
                        T data = JsonCodec.data(raw, type);
                        if (data != null && validResult(data)) return data;
                    } catch (IOException invalid) { /* 写入可能已提交，不能当作明确失败。 */ }
                }
                unreadable = true;
                code = "INVALID_RESPONSE";
                break;
            }
            throw new GroupBuyException(unreadable ? PROTOCOL : TRANSPORT, op.name(), status, code, requestId,
                    attempts, attempts == 0 ? NOT_SENT : op.read ? READ_FAILED : UNKNOWN,
                    op.read ? RETRY_LATER : (op == Operation.INVITE || op == Operation.LAUNCH) ? RECONCILE : QUERY_ORDER);
        } finally {
            try { observer.completed(op.name(), requestId, attempts, code, elapsed(start)); }
            catch (RuntimeException ignored) { /* 监控异常不能改变已提交的交易结果。 */ }
        }
    }

    private boolean validResult(Object value) {
        if (value instanceof LockedOrder) {
            LockedOrder lock = (LockedOrder) value;
            return lock.getOrderId() != null && lock.getTeamId() != null && lock.getTradeOrderStatus() != null
                    && lock.getPayPrice() != null && lock.getPayDeadline() != null;
        }
        if (value instanceof PaymentResult) {
            PaymentResult result = (PaymentResult) value;
            return result.getOrderStatus() != null && result.getTeamStatus() != null && result.getRefundRequired() != null;
        }
        if (value instanceof OrderSnapshot) return ((OrderSnapshot) value).getOrderStatus() != null;
        if (value instanceof RefundResult) return ((RefundResult) value).getRefundCode() != null;
        if (value instanceof Invite) return ((Invite) value).getInviteId() != null;
        if (value instanceof TeamProgress) return ((TeamProgress) value).getStatus() != null;
        if (value instanceof SkipBalance) return ((SkipBalance) value).getAvailable() != null;
        if (value instanceof SkipResult) return ((SkipResult) value).getTeamId() != null
                && Integer.valueOf(4).equals(((SkipResult) value).getOrderStatus());
        if (value instanceof TagPage) return ((TagPage) value).getItems() != null;
        if (value instanceof Launch) return ((Launch) value).getLaunchUrl() != null
                && Integer.valueOf(60).equals(((Launch) value).getExpiresInSeconds());
        if (value instanceof Trial) return ((Trial) value).getActivityId() != null;
        return true;
    }

    private int elapsed(long start) { return (int) TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start); }

    private boolean pause(long start) {
        int delay = ThreadLocalRandom.current().nextInt(100, 301);
        if (elapsed(start) + delay >= budget) return false;
        try { Thread.sleep(delay); return true; }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
