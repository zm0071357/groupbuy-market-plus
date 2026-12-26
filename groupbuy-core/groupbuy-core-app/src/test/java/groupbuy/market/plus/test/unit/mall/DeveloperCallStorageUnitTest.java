package groupbuy.market.plus.test.unit.mall;

import groupbuy.market.plus.infrastructure.dao.DeveloperCallDao;
import groupbuy.market.plus.infrastructure.adapter.port.DeveloperCallWriter;
import groupbuy.market.plus.domain.mall.model.valobj.DeveloperCall;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import static org.junit.Assert.*;

public class DeveloperCallStorageUnitTest {
    @Test public void ignoresInternalMallsAndRetainsOnlyMetadata() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var db = new JdbcTemplate(source);
        db.execute("create table group_buy_mall(mall_id varchar(32),mall_scope varchar(12))");
        db.update("insert into group_buy_mall values('a','EXTERNAL'), ('b','INTERNAL')");
        db.execute("create table notify_task(mall_id varchar(32),mall_event_id varchar(64),notify_count int,team_id varchar(64),mall_out_trade_no varchar(64))");
        db.update("insert into notify_task values('a','MALL_TEAM:T1',4,'T1',null)");
        db.execute("""
            create table developer_call_log (
             id bigint auto_increment primary key, mall_id varchar(32),kind varchar(12),operation varchar(48),
             request_id varchar(36),related_id varchar(36),test_mode boolean,succeeded boolean,
             code varchar(64),http_status int,elapsed_ms int,attempt int,out_trade_no varchar(64),
             order_id varchar(64),team_id varchar(64),event_id varchar(128),created_at timestamp)
            """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/developer_call_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(DeveloperCallDao.class);
        for (String mall : new String[]{"a","b"}) {
            var log = new DeveloperCall(mall,"NOTIFY","TEAM_NOTIFY",DeveloperCall.newId(),null,false,false,
                    "HTTP_401",401,32,null,null,null,"MALL_TEAM:T1",Instant.now(),2);
            assertEquals("a".equals(mall) ? 1 : 0,dao.insert(log));
        }
        assertEquals(2,(int)db.queryForObject("select attempt from developer_call_log",Integer.class));
        assertEquals("T1",db.queryForObject("select team_id from developer_call_log",String.class));
        dao.insert(new DeveloperCall("a","API","LOCK",DeveloperCall.newId(),null,false,true,"0000",200,
                5,"bad key",null,null,null,Instant.now().minus(31, ChronoUnit.DAYS),null));
        assertNull(db.queryForObject("select out_trade_no from developer_call_log where kind='API'",String.class));
        var writer = new DeveloperCallWriter(dao,30);
        try {
            assertEquals(1,writer.purgeExpired());
            assertEquals(1,(int)db.queryForObject("select count(*) from developer_call_log",Integer.class));
        } finally { writer.destroy(); }
    }
}
