package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import groupbuy.ops.infrastructure.dao.DeveloperLogDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DeveloperLogsTest {
    @Test void usesBoundMallStableCursorAndExplicitTrialRelationship() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE developer_call_log (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,mall_id VARCHAR(32),kind VARCHAR(12),operation VARCHAR(48),
                request_id VARCHAR(36),related_id VARCHAR(36),test_mode BOOLEAN DEFAULT FALSE,succeeded BOOLEAN,
                code VARCHAR(64),http_status INT,elapsed_ms INT,attempt INT,out_trade_no VARCHAR(64),order_id VARCHAR(64),
                team_id VARCHAR(64),event_id VARCHAR(128),config_revision BIGINT,created_at timestamp default current_timestamp)
                """);
        jdbc.update("INSERT INTO developer_call_log(mall_id,kind,operation,request_id,succeeded,code,elapsed_ms) VALUES ('a','API','TRIAL','r1',true,'0000',5)");
        jdbc.update("INSERT INTO developer_call_log(mall_id,kind,operation,request_id,related_id,succeeded,code,elapsed_ms,out_trade_no,team_id) VALUES ('a','API','LOCK','r2','r1',true,'0000',12,'same','T1')");
        jdbc.update("INSERT INTO developer_call_log(mall_id,kind,operation,request_id,related_id,succeeded,code,elapsed_ms) VALUES ('a','SERVICE','CUSTOMER','r3','r1',true,'OK',7)");
        jdbc.update("INSERT INTO developer_call_log(mall_id,kind,operation,request_id,succeeded,code,elapsed_ms,out_trade_no) VALUES ('b','API','LOCK','r4',true,'0000',6,'same')");
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/developer_log_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(DeveloperLogDao.class);
        jdbc.execute("CREATE TABLE ops_developer_mall (mall_id varchar(32) primary key)");
        jdbc.update("INSERT INTO ops_developer_mall VALUES('a')");
        jdbc.execute("CREATE TABLE ops_shop_authorization_configuration (mall_id varchar(32),verification_url varchar(100))");
        jdbc.execute("CREATE TABLE ops_mall_shop_directory_configuration (mall_id varchar(32),directory_url varchar(100))");
        jdbc.execute("CREATE TABLE ops_mall_sku_service (mall_id varchar(32),search_url varchar(100),verify_url varchar(100))");
        jdbc.execute("CREATE TABLE ops_mall_customer_profile_configuration (mall_id varchar(32),profile_url varchar(100))");
        jdbc.update("INSERT INTO ops_mall_sku_service VALUES('a','https://example.test/sku',null)");
        assertEquals(1,dao.insert("a",new Result("r5","SKU_SEARCH",true,"OK",200,4,"不可写入表的测试正文"),7L));
        var checks = dao.checks("a",7,Instant.EPOCH);
        assertEquals(5,checks.size());
        assertTrue(checks.get(2).configured());
        assertTrue(checks.get(2).passed());
        assertFalse(checks.get(4).required());
        assertNull(dao.checks("a",8,Instant.EPOCH).get(2).passed());
        assertNotNull(dao.lastAuthenticatedCall("a",Instant.EPOCH));
        assertNull(dao.lastAuthenticatedCall("c",Instant.EPOCH));
        var scope = new Filter(null,null,null,null,"OUT_TRADE_NO","same",0,20,Instant.EPOCH);
        assertEquals(List.of("r3","r2","r1"),dao.list("a",scope,"T1",List.of("same")).stream().map(Call::requestId).toList());
        assertEquals(1,dao.list("a",new Filter("API",null,true,false,null,null,2,10,Instant.EPOCH),null,List.of()).size());
        assertTrue(dao.list("a",new Filter("API",null,null,null,null,null,0,10,Instant.now().plusSeconds(60)),null,List.of()).isEmpty());
        assertTrue(dao.list("c",scope,null,List.of()).isEmpty());
    }
}
