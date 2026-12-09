package groupbuy.ops.config;

import groupbuy.ops.trigger.startup.OpsBootstrapRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 装配首个超级管理员的启动初始化入口。 */
@Configuration(proxyBeanMethods = false)
public class OpsBootstrapConfiguration {

    /** 将部署侧的初始化凭据传给启动回调。 */
    @Bean
    OpsBootstrapRunner initializeSuperAdmin(
            @Value("${groupbuy.ops.bootstrap.username:}") String username,
            @Value("${groupbuy.ops.bootstrap.password:}") String password) {
        return new OpsBootstrapRunner(username, password);
    }
}
