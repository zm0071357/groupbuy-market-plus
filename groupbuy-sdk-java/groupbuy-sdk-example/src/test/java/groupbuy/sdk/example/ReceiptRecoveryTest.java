package groupbuy.sdk.example;

import groupbuy.sdk.model.*;
import groupbuy.sdk.server.notify.Receipt;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ReceiptRecoveryTest {
    private JdbcTemplate db;
    private DataSourceTransactionManager manager;
    private ReceiptService inbox;

    @BeforeEach void init() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa","");
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(source);
        db = new JdbcTemplate(source);
        manager = new DataSourceTransactionManager(source);
        inbox = new ReceiptService(db,manager);
        db.update("insert into example_orders values ('a','shop','team','one','PAID',90), ('a','shop','team','two','NEW',0)");
    }

    @Test void rollbackLostAckRestartAndConflict() {
        var event = new TeamTimeout("timeout","a","shop",1L,"team","digest",List.of("one","two"));
        db.execute("alter table example_action add constraint break_second check (order_no <> 'two')");
        assertThrows(RuntimeException.class, () -> inbox.onTeamTimeout(event));
        assertEquals(0, count("example_receipt"));
        assertEquals(0, count("example_action"));
        db.execute("alter table example_action drop constraint break_second");
        assertEquals(Receipt.ACCEPTED,inbox.onTeamTimeout(event));
        var restarted = new ReceiptService(db,manager);
        assertEquals(Receipt.DUPLICATE,restarted.onTeamTimeout(event));
        assertEquals(Receipt.CONFLICT,restarted.onTeamTimeout(new TeamTimeout(
                "timeout","a","shop",1L,"team","different",List.of("one","two"))));
        assertEquals(1,count("example_receipt"));
        assertEquals(2,count("example_action"));
        new ActionWorker(db,manager).drain();
        new ActionWorker(db,manager).drain();
        assertEquals("REFUNDED",state("one"));
        assertEquals("CLOSED",state("two"));
        assertEquals(1,count("example_effect"));
    }

    @Test void virtualTeamNeverFulfilsRefundedOrderOrRemainder() {
        db.update("update example_orders set order_state='REFUNDED' where order_no='one'");
        var close = new OrderCloseRequired("close","a","shop",1L,"team","d","o","two");
        assertEquals(Receipt.ACCEPTED,inbox.onOrderCloseRequired(close));
        var complete = new TeamCompleted("complete","a","shop",1L,"team","d2",List.of("one"),"VIRTUAL",1,1);
        assertEquals(Receipt.ACCEPTED,inbox.onTeamCompleted(complete));
        new ActionWorker(db,manager).drain();
        assertEquals("REFUNDED",state("one"));
        assertEquals("CLOSED",state("two"));
        assertEquals(0,count("example_effect"));
    }

    @Test void foreignOrdersAreNeverAcknowledged() {
        assertEquals(Receipt.CONFLICT,inbox.onTeamTimeout(new TeamTimeout(
                "timeout","a","foreign",1L,"team","d",List.of("one"))));
        assertEquals(0,count("example_receipt"));
    }
    private String state(String order) {
        return db.queryForObject("select order_state from example_orders where order_no=?",String.class,order);
    }
    private int count(String table) { return db.queryForObject("select count(*) from "+table,Integer.class); }
}
