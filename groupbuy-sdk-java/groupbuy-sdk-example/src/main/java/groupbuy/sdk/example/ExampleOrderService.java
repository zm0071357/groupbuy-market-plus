package groupbuy.sdk.example;

import groupbuy.sdk.client.GroupBuyClient;
import groupbuy.sdk.example.offline.PlatformStub;
import groupbuy.sdk.model.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static groupbuy.sdk.example.ExampleProviders.*;

/** 仅使用模拟支付和本地履约记录。联调模式连接明确指定的隔离商城。 */
@Service
@org.springframework.context.annotation.Profile("!test-notify")
public class ExampleOrderService {
    private final GroupBuyClient client;
    private final JdbcTemplate db;
    private final ActionWorker worker;
    private final PlatformStub offline;
    private final String mall;
    private final Environment env;
    public ExampleOrderService(GroupBuyClient client, JdbcTemplate db, ActionWorker worker,
            ObjectProvider<PlatformStub> stub, @Value("${groupbuy.mall-id}") String mall, Environment env) {
        this.client = client;
        this.db = db;
        this.worker = worker;
        this.offline = stub.getIfAvailable();
        this.mall = mall;
        this.env = env;
    }

    public record Report(String runId, int fulfilled, int refunded, int closed, int events) {}

    /** 每次运行使用独立的订单前缀，绝不重置其他演练记录。 */
    public Report run() {
        String run = "demo-"+UUID.randomUUID().toString().substring(0,12);
        worker.drain();
        String first = run+"-1", second = run+"-2";
        Trial trial = client.trial(new TrialRequest(SHOP,"user-1001",SKU));
        Tier tier = trial.getTiers().stream().filter(t -> Integer.valueOf(2).equals(t.getTargetCount())).findFirst()
                .orElseThrow(() -> new IllegalStateException("请先在隔离商城发布两人团"));
        String team = buy(trial.getActivityId(),tier.getTierId(),first,"user-1001",null,true);
        buy(trial.getActivityId(),tier.getTierId(),second,"user-1002",team,true);
        if (offline != null) {
            deliver(team,"TEAM_COMPLETED",List.of(first,second));
            String third = run+"-3", fourth = run+"-4";
            String timeout = buy(trial.getActivityId(),tier.getTierId(),third,"user-1003",null,true);
            buy(trial.getActivityId(),tier.getTierId(),fourth,"user-1004",timeout,false);
            deliver(timeout,"TEAM_TIMEOUT",List.of(third,fourth));
            worker.drain();
            if (count(run,"REFUNDED") == 1) {
                client.reportRefund(RefundReport.succeeded(SHOP,third,"refund-"+third,Instant.now()));
            }
        } else {
            long deadline = System.nanoTime() + 90_000_000_000L;
            while (count(run,"FULFILLED") < 2 && System.nanoTime() < deadline) {
                worker.drain();
                try { Thread.sleep(500); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("联调被中断");
                }
            }
        }
        if (!Integer.valueOf(4).equals(client.getOrder(new OrderQuery(SHOP,first)).getOrderStatus())) {
            throw new IllegalStateException("平台订单还未成团结算");
        }
        int events = db.queryForObject("SELECT COUNT(DISTINCT event_id) FROM example_action WHERE mall_id=? AND order_no LIKE ?",
                Integer.class,mall,run+"-%");
        Report report = new Report(run,count(run,"FULFILLED"),count(run,"REFUNDED"),count(run,"CLOSED"),events);
        if (report.fulfilled()!=2 || (offline != null && (report.refunded()!=1 || report.closed()!=1 || events!=2))) {
            throw new IllegalStateException("演练结果未达到预期 "+report);
        }
        return report;
    }

    private String buy(Long activity,Long tier,String order,String user,String team,boolean paid) {
        db.update("INSERT INTO example_orders VALUES (?,?,?,?,'PENDING',0)",mall,SHOP,team==null?"":team,order);
        LockedOrder locked = team==null ? client.open(new OpenRequest(SHOP,user,SKU,activity,order,tier,null))
                : client.join(new JoinRequest(SHOP,user,SKU,activity,order,tier,team));
        if (locked.getTradeOrderStatus()!=0 || !locked.getPayDeadline().isAfter(Instant.now())) {
            throw new IllegalStateException("当前原单不可发起支付");
        }
        BigDecimal due = locked.getPayPrice().subtract(new BigDecimal("5.00")).add(new BigDecimal("6.00"));
        db.update("UPDATE example_orders SET team_id=?,order_state=?,amount=? WHERE mall_id=? AND order_no=?",
                locked.getTeamId(),paid?"PAID":"NEW",paid?due:BigDecimal.ZERO,mall,order);
        if (paid) {
            var result = client.confirmPayment(new PaymentRequest(SHOP,user,order,Instant.now()));
            if (Boolean.TRUE.equals(result.getRefundRequired())) {
                worker.refundLatePayment(mall,SHOP,order,due);
                throw new IllegalStateException("迟到付款已登记模拟退款，此单不能继续参团");
            }
        }
        return locked.getTeamId();
    }

    private int count(String run,String state) {
        return db.queryForObject("SELECT COUNT(*) FROM example_orders WHERE mall_id=? AND order_no LIKE ? AND order_state=?",
                Integer.class,mall,run+"-%",state);
    }
    private void deliver(String team,String type,List<String> orders) {
        try { offline.deliver(env.getRequiredProperty("local.server.port",Integer.class),team,type,orders); }
        catch (Exception failure) { throw new IllegalStateException("本地回调演练未成功",failure); }
    }
}
