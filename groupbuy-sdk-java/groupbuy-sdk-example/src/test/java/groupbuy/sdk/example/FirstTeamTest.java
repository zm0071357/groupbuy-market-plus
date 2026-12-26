package groupbuy.sdk.example;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import static org.junit.jupiter.api.Assertions.*;

/** 启动示例应用，使用真实接收端的本机 HTTP 入口测试同一事件重投。 */
class FirstTeamTest {
    @Test void twoRealOrdersOnlyFulfilOnce() {
        try (var context = SpringApplication.run(ExampleApplication.class,"--spring.profiles.active=offline",
                "--server.port=0","--spring.datasource.url=jdbc:h2:mem:demo;DB_CLOSE_DELAY=-1")) {
            var report = context.getBean(ExampleOrderService.class).run();
            assertEquals(2, report.fulfilled());
            assertEquals(1, report.refunded());
            assertEquals(1, report.closed());
            assertEquals(2, report.events());
        }
    }
}
