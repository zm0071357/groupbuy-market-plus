package groupbuy.ops.trigger.startup;

import groupbuy.ops.cases.account.ops.IOpsSystemCaseService;
import jakarta.annotation.Resource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/** 启动时按部署侧配置初始化首个超级管理员。 */
public class OpsBootstrapRunner implements ApplicationRunner {

    private final String username;
    private final String password;

    @Resource
    private IOpsSystemCaseService system;

    /** 接收成对配置的初始化凭据。凭据均为空时跳过初始化。 */
    public OpsBootstrapRunner(String username, String password) {
        if (username.isBlank() != password.isBlank()) {
            throw new IllegalStateException("超级管理员初始化账号和密码须同时提供");
        }
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (!username.isBlank()) {
            system.bootstrap(username, password);
        }
    }
}
