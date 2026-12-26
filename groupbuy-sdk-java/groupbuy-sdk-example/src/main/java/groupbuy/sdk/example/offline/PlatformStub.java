package groupbuy.sdk.example.offline;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.sdk.client.http.HttpRequest;
import groupbuy.sdk.client.http.HttpResponse;
import groupbuy.sdk.client.http.HttpTransport;
import groupbuy.sdk.server.security.WebhookKeyProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

/** 独立模拟平台，仅 offline 装配。客户端请求不出网，通知通过本机 HTTP 进入真实 Starter。 */
@Component
@Profile("offline")
public class PlatformStub implements HttpTransport, WebhookKeyProvider {
    private final ObjectMapper mapper = new ObjectMapper();
    private final byte[] key = new byte[32];
    private final Map<String,String> teams = new HashMap<>();
    private final Set<String> paid = new HashSet<>();

    public PlatformStub() { new SecureRandom().nextBytes(key); }
    @Override public List<String> verificationKeys() { return List.of(Base64.getEncoder().encodeToString(key)); }

    @Override public synchronized HttpResponse execute(HttpRequest request) throws IOException {
        var requestBody = request.getBody();
        var q = requestBody == null ? mapper.createObjectNode() : mapper.readTree(requestBody);
        var data = mapper.createObjectNode();
        String path = request.getUri().getPath();
        String order = q.path("outTradeNo").asText();
        if (path.equals("/index/calc")) {
            data.put("activityId",100123);
            data.putObject("goods").put("goodsId","TEA-001").put("payPrice",89);
            data.putArray("tiers").addObject().put("tierId",101).put("targetCount",2).put("memberPrice",89).put("leaderPrice",89);
        } else if (path.equals("/trade/lock_order")) {
            if (!q.has("teamId") && !q.has("teamResultCallbackUrl")) throw new IOException("开团缺少通知地址");
            String team = teams.computeIfAbsent(order, ignored -> q.path("teamId").asText("T"+teams.size()));
            data.put("orderId","O"+order).put("teamId",team).put("tradeOrderStatus",0)
                    .put("payPrice",89).put("payDeadline",Instant.now().plusSeconds(900).toString());
        } else if (path.equals("/trade/settle_order")) {
            if (!teams.containsKey(order) || q.has("amount") || !q.has("outTradeNoPayTime")) throw new IOException("付款确认参数不合法");
            boolean fresh = paid.add(order);
            boolean full = paid.stream().filter(o -> teams.get(o).equals(teams.get(order))).count() == 2;
            data.put("orderStatus",full ? 4 : 1).put("teamStatus",full ? 1 : 0).put("teamId",teams.get(order))
                    .put("outTradeNo",order).put("isComplete",full && fresh).put("refundRequired",false);
        } else if (path.startsWith("/trade/orders/")) {
            String no = path.substring(path.lastIndexOf('/')+1);
            data.put("outTradeNo",no).put("orderId","O"+no).put("teamId",teams.get(no)).put("orderStatus",4).put("teamStatus",1);
        } else if (path.equals("/trade/refund_result")) {
            if (!"SUCCEEDED".equals(q.path("status").asText())) throw new IOException("退款尚未确认");
            return new HttpResponse(200,"{\"code\":\"0000\",\"data\":null}");
        } else throw new IOException("演练未定义此操作");
        return new HttpResponse(200,mapper.writeValueAsBytes(Map.of("code","0000","data",data)));
    }

    /** 通过与 SDK 无共享代码的签名器投递同一事件，检查真实 HTTP 应答。 */
    public void deliver(int port, String team, String type, List<String> orders) throws Exception {
        String id = "MALL_TEAM:"+team;
        byte[] raw = mapper.writeValueAsBytes(Map.of("mallId","1000000001","merchantId","qinghe-01","teamId",team,
                "eventId",id,"type",type,"activityId",100123,"outTradeNos",orders));
        String time = Long.toString(Instant.now().getEpochSecond());
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key,"HmacSHA256"));
        mac.update((time+"\n").getBytes(StandardCharsets.UTF_8));
        String signature = HexFormat.of().formatHex(mac.doFinal(raw));
        for (int i=0; i<2; i++) {
            var http = (HttpURLConnection)new URL("http://127.0.0.1:"+port+"/groupbuy/trade/notify").openConnection();
            try {
                http.setDoOutput(true);
                http.setInstanceFollowRedirects(false);
                http.setConnectTimeout(3000);
                http.setReadTimeout(5000);
                http.setRequestProperty("Content-Type","application/json");
                http.setRequestProperty("X-GroupBuy-Event-Id",id);
                http.setRequestProperty("X-GroupBuy-Timestamp",time);
                http.setRequestProperty("X-GroupBuy-Signature",signature);
                try (var out = http.getOutputStream()) { out.write(raw); }
                if (http.getResponseCode()!=200) throw new IOException("通知接收失败 HTTP "+http.getResponseCode());
                try (var in = http.getInputStream()) {
                    if (!"success".equals(new String(in.readAllBytes(),StandardCharsets.UTF_8))) throw new IOException("应答格式错误");
                }
            } finally { http.disconnect(); }
        }
    }
}
