package groupbuy.sdk.example;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;

/** 示例商城负责逐单执行和补偿。只更新本地演练账本，不调用真实支付或物流。 */
@Service
@org.springframework.context.annotation.Profile("!test-notify")
public class ActionWorker {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private record Action(String mall,String event,String order,String type) {}
    private record State(String value,BigDecimal amount) {}
    public ActionWorker(JdbcTemplate db, PlatformTransactionManager manager) {
        this.db = db;
        tx = new TransactionTemplate(manager);
    }

    /** 启动和演练时读取未完成动作，单笔失败不会回滚其他订单。 */
    public int drain() {
        var actions = db.query("""
                SELECT mall_id,event_id,order_no,action_name FROM example_action
                WHERE completed=FALSE AND next_attempt<=CURRENT_TIMESTAMP
                ORDER BY next_attempt,mall_id,event_id,order_no LIMIT 100
                """, (rs,n) -> new Action(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4)));
        int processed = 0;
        for (Action a : actions) {
            try {
                tx.executeWithoutResult(status -> process(a));
                processed++;
            } catch (RuntimeException failed) {
                db.update("""
                        UPDATE example_action SET attempts=attempts+1, last_error=?,
                        next_attempt=DATEADD('SECOND',5,CURRENT_TIMESTAMP)
                        WHERE mall_id=? AND event_id=? AND order_no=? AND completed=FALSE
                        """, failed.getClass().getSimpleName(),a.mall,a.event,a.order);
            }
        }
        return processed;
    }

    /** 关单后渠道才确认收款。以原支付记录为依据，按订单幂等登记退款。 */
    public void refundLatePayment(String mall, String shop, String order, BigDecimal paid) {
        if (paid == null || paid.signum() <= 0) throw new IllegalArgumentException("须核实原支付金额");
        tx.executeWithoutResult(status -> {
            int changed = db.update("""
                    UPDATE example_orders SET order_state='REFUNDED', amount=?
                    WHERE mall_id=? AND shop_id=? AND order_no=? AND order_state IN ('CLOSED','PAID')
                    """,paid,mall,shop,order);
            if (changed == 1) {
                db.update("INSERT INTO example_effect VALUES (?,?,'REFUNDED',?)",mall,order,paid);
                return;
            }
            Integer same = db.queryForObject("""
                    SELECT COUNT(*) FROM example_orders WHERE mall_id=? AND shop_id=? AND order_no=?
                    AND amount=? AND order_state='REFUNDED'
                    """,Integer.class,mall,shop,order,paid);
            if (!Integer.valueOf(1).equals(same)) throw new IllegalStateException("退款结果冲突，请先核对原单");
        });
    }

    private void process(Action a) {
        int claimed = db.update("""
                UPDATE example_action SET completed=TRUE, attempts=attempts+1, last_error=NULL
                WHERE mall_id=? AND event_id=? AND order_no=? AND completed=FALSE
                """,a.mall,a.event,a.order);
        if (claimed == 0) return;
        State state = db.queryForObject("""
                SELECT order_state,amount FROM example_orders WHERE mall_id=? AND order_no=? FOR UPDATE
                """,(rs,n) -> new State(rs.getString(1),rs.getBigDecimal(2)),a.mall,a.order);
        boolean fulfil = a.type.equals("TEAM_COMPLETED");
        if ("NEW".equals(state.value) && fulfil) throw new IllegalStateException("实际付款状态待核实");
        if (!"NEW".equals(state.value) && !"PAID".equals(state.value)) return;
        String target = "NEW".equals(state.value) ? "CLOSED" : fulfil ? "FULFILLED" : "REFUNDED";
        if (db.update("UPDATE example_orders SET order_state=? WHERE mall_id=? AND order_no=? AND order_state=?",
                target,a.mall,a.order,state.value) != 1) throw new IllegalStateException("商城订单状态已变化");
        if (!"CLOSED".equals(target)) {
            db.update("INSERT INTO example_effect(mall_id,order_no,effect,amount) VALUES (?,?,?,?)",
                    a.mall,a.order,target,state.amount);
        }
    }
}
