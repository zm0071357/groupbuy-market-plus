package groupbuy.sdk.example;

import groupbuy.sdk.model.*;
import groupbuy.sdk.server.notify.Receipt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RefundAndVirtualTeamTest {
    @Test void restartReplaysOnlyPendingOrdersAndLatePaymentRefundsOnce(@TempDir Path dir) {
        String url = "jdbc:h2:file:" + dir.resolve("order-ledger").toAbsolutePath();
        var db = new DriverManagerDataSource(url, "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(db);
        var jdbc = new JdbcTemplate(db);
        jdbc.update("""
                INSERT INTO example_orders VALUES ('a','s1','t','A','PAID',90), ('a','s1','t','B','REFUNDED',90),
                ('a','s1','t','C','NEW',0), ('b','s2','t','A','PAID',89)
                """);
        var inbox = new ReceiptService(jdbc, new DataSourceTransactionManager(db));
        var closed = new OrderCloseRequired("close","a","s1",10L,"t","h1","id","C");
        var virtual = new TeamCompleted("done","a","s1",10L,"t","h2", List.of("A","B"),"VIRTUAL",2,1);
        assertEquals(Receipt.ACCEPTED,inbox.onOrderCloseRequired(closed));
        assertEquals(Receipt.ACCEPTED,inbox.onTeamCompleted(virtual));
        var reopened = new DriverManagerDataSource(url, "sa", "");
        var worker = new ActionWorker(new JdbcTemplate(reopened),new DataSourceTransactionManager(reopened));
        assertEquals(3,worker.drain());
        assertEquals(0,worker.drain());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM example_effect WHERE effect='FULFILLED'",Integer.class));
        assertEquals("PAID",jdbc.queryForObject("SELECT order_state FROM example_orders WHERE mall_id='b'",String.class));
        worker.refundLatePayment("a","s1","C",new BigDecimal("90.00"));
        worker.refundLatePayment("a","s1","C",new BigDecimal("90.00"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM example_effect WHERE effect='REFUNDED' AND amount=90",Integer.class));
    }
}
