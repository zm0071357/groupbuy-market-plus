package groupbuy.market.plus.config;

import groupbuy.market.plus.infrastructure.id.SnowflakeTeamIdGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** 根据当前部署实例的节点编号装配组队发号器。 */
@Configuration
public class TeamIdConfig {

    /** 每个 Core 进程持有一个发号器，序列在本进程内按毫秒递增。 */
    @Bean
    public SnowflakeTeamIdGenerator snowflakeTeamIdGenerator(@Value("${groupbuy.team-id.worker-id}") int workerId) {
        return new SnowflakeTeamIdGenerator(workerId, Clock.systemUTC());
    }
}
