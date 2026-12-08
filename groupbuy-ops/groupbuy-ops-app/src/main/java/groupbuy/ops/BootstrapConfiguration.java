package groupbuy.ops;

import groupbuy.ops.cases.system.IOpsSystemCase;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 开启部署侧初始化配置时创建首个超级管理员。 */
@Configuration
public class BootstrapConfiguration {

    @Resource
    private IOpsSystemCase system;

    @Bean
    ApplicationRunner initializeSuperAdmin(
            @Value("${groupbuy.ops.bootstrap.username:}") String username,
            @Value("${groupbuy.ops.bootstrap.password:}") String password) {
        if (username.isBlank() != password.isBlank()) {
            throw new IllegalStateException("超级管理员初始化账号和密码须同时提供");
        }
        return arguments -> {
            if (!username.isBlank()) {
                system.bootstrap(username, password);
            }
        };
    }
}
