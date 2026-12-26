package groupbuy.sdk.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.env.Profiles;

/** 独立演练进程，演练结束释放本进程的测试资源。 */
@SpringBootApplication
public class ExampleApplication {
    public static void main(String[] args) {
        var context = SpringApplication.run(ExampleApplication.class,args);
        if (context.getEnvironment().acceptsProfiles(Profiles.of("test-notify"))) {
            System.out.println("联调接收端已启动，仅监听 /groupbuy/trade/test-notify");
            return;
        }
        try (context) {
            var env = context.getEnvironment();
            if (env.acceptsProfiles(Profiles.of("integration"))) {
                if (env.acceptsProfiles(Profiles.of("offline")) || !"YES".equals(env.getProperty("GROUPBUY_CONFIRM_ISOLATED"))) {
                    throw new IllegalStateException("联调仅允许使用明确选择的隔离商城");
                }
            } else if (!env.acceptsProfiles(Profiles.of("offline"))) {
                throw new IllegalStateException("请选择 offline 或 integration");
            }
            System.out.println("商城演练完成 " + context.getBean(ExampleOrderService.class).run());
        }
    }
}
