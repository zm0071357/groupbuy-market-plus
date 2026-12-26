package groupbuy.sdk.example;

import groupbuy.sdk.model.*;
import groupbuy.sdk.server.notify.Receipt;
import groupbuy.sdk.server.notify.TradeNotificationHandler;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionDefinition;
import java.util.List;

/** 商城侧示例。先持久化事件和逐单任务，独立事务提交后才返回可靠接收结果。 */
@Service
@org.springframework.context.annotation.Profile("!test-notify")
public class ReceiptService implements TradeNotificationHandler {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    public ReceiptService(JdbcTemplate db, PlatformTransactionManager manager) {
        this.db = db;
        tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override public Receipt onTeamCompleted(TeamCompleted e) {
        return save(e.getMallId(), e.getMerchantId(), e.getTeamId(), e.getEventId(), e.getPayloadDigest(),
                "TEAM_COMPLETED", e.getOutTradeNos());
    }
    @Override public Receipt onTeamTimeout(TeamTimeout e) {
        return save(e.getMallId(), e.getMerchantId(), e.getTeamId(), e.getEventId(), e.getPayloadDigest(),
                "TEAM_TIMEOUT", e.getOutTradeNos());
    }
    @Override public Receipt onOrderCloseRequired(OrderCloseRequired e) {
        return save(e.getMallId(), e.getMerchantId(), e.getTeamId(), e.getEventId(), e.getPayloadDigest(),
                "ORDER_CLOSE_REQUIRED", List.of(e.getOutTradeNo()));
    }

    private Receipt save(String mall, String shop, String team, String event, String digest, String type, List<String> orders) {
        try {
            return tx.execute(status -> {
                for (String order : orders) {
                    Integer matched = db.queryForObject("""
                            SELECT COUNT(*) FROM example_orders
                            WHERE mall_id=? AND shop_id=? AND team_id=? AND order_no=?
                            """, Integer.class, mall,shop,team,order);
                    if (!Integer.valueOf(1).equals(matched)) return Receipt.CONFLICT;
                }
                db.update("INSERT INTO example_receipt(mall_id,event_id,shop_id,team_id,event_type,digest) VALUES (?,?,?,?,?,?)",
                        mall,event,shop,team,type,digest);
                for (String order : orders) {
                    db.update("INSERT INTO example_action(mall_id,event_id,order_no,action_name) VALUES (?,?,?,?)",
                            mall,event,order,type);
                }
                return Receipt.ACCEPTED;
            });
        } catch (DuplicateKeyException duplicate) {
            // 在原事务回滚后重新读取已提交记录，只有相同商城、事件和原文才能安全确认。
            return tx.execute(status -> {
                var values = db.queryForList("SELECT TRIM(digest) FROM example_receipt WHERE mall_id=? AND event_id=?",
                        String.class,mall,event);
                if (values.isEmpty()) return Receipt.RETRY;
                return digest.equals(values.get(0)) ? Receipt.DUPLICATE : Receipt.CONFLICT;
            });
        }
    }
}
