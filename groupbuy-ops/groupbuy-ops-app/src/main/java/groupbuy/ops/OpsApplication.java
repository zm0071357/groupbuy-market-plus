package groupbuy.ops;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 内部运营服务的独立启动入口。 */
@SpringBootApplication
@MapperScan({"groupbuy.ops.infrastructure.system.dao", "groupbuy.ops.infrastructure.onboarding"})
@EnableScheduling
public class OpsApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpsApplication.class, args);
    }
}
