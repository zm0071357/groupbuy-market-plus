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

    private void shop(String value) { id(value, 128, "merchantId"); }
    private void shortId(String value, String field) { require(id(value, 32, field).length() <= 32, field); }

    private enum Operation {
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
                if (status == 200 && "0000".equals(code)) {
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
                    op.read ? RETRY_LATER : QUERY_ORDER);
        } finally {
            try { observer.completed(op.name(), requestId, attempts, code, elapsed(start)); }
            catch (RuntimeException ignored) { /* 监控异常不能改变已提交的交易结果。 */ }
        }
    }

    private boolean validResult(Object value) {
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
