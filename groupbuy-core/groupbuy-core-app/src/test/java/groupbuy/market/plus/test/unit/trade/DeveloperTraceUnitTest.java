package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.infrastructure.dao.DeveloperTraceDao;
import groupbuy.market.plus.infrastructure.adapter.repository.DeveloperTraceRepository;
import groupbuy.market.plus.domain.trade.service.DeveloperTraceService;
import groupbuy.market.plus.types.exception.AppException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static org.junit.Assert.*;

public class DeveloperTraceUnitTest {
    @Test public void resolvesOnlyTheSelectedMallsOrderTeamAndTask() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("create table group_buy_team(mall_id varchar(32),team_id varchar(64),status int,target_count int,complete_count int,lock_count int,virtual_completed boolean,create_time timestamp,update_time timestamp,end_time timestamp)");
        jdbc.execute("create table group_buy_team_order(id bigint,mall_id varchar(32),team_id varchar(64),order_id varchar(64),out_trade_no varchar(64),status int,create_time timestamp,out_trade_no_pay_time timestamp,out_refund_no_complete_time timestamp)");
        jdbc.execute("create table notify_task(id bigint,mall_id varchar(32),team_id varchar(64),mall_event_id varchar(64),task_type int,notify_status int,notify_count int,create_time timestamp,update_time timestamp,next_notify_at timestamp)");
        for (String mall : List.of("a","b")) {
            jdbc.update("insert into group_buy_team values(?,?,1,2,2,2,false,now(),now(),now())",mall,"T"+mall);
            jdbc.update("insert into group_buy_team_order values(1,?,?,?,'Same',4,now(),now(),null)",mall,"T"+mall,"O"+mall);
            jdbc.update("insert into notify_task values(1,?,?,?,6,2,1,now(),now(),now())",mall,"T"+mall,"MALL_TEAM:T"+mall);
        }
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/developer_trace_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(DeveloperTraceDao.class);
        var service = new DeveloperTraceService(new DeveloperTraceRepository(dao));
        for (var item : Map.of("OUT_TRADE_NO","Same","ORDER_ID","Oa","TEAM_ID","Ta","EVENT_ID","MALL_TEAM:Ta").entrySet()) {
            var snapshot = service.trace("a",item.getKey(),item.getValue());
            assertEquals("Ta",snapshot.team().teamId());
            assertEquals("Oa",snapshot.orders().get(0).orderId());
            assertEquals("MALL_TEAM:Ta",snapshot.tasks().get(0).eventId());
            assertEquals(1,snapshot.tasks().get(0).attempts());
        }
        assertNull(service.trace("a","ORDER_ID","Ob").team());
        assertNull(service.trace("a","EVENT_ID","MALL_TEAM:Tb").team());
        assertThrows(AppException.class, () -> service.trace("a","USER_ID","person"));
    }
}
